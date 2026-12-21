// Decide, cuadro a cuadro, si la persona frente a la cámara frontal se está cepillando.
// No ve el cepillo: busca lo que el cepillado hace con el cuerpo, una mano en la boca que
// no deja de moverse en vaivén. Las distancias se miden en anchos de hombros (funciona a
// cualquier distancia del teléfono) y la mano se mide respecto a la boca (mover la cabeza o
// el teléfono no cuenta como cepillado).

// Índices de MediaPipe Pose.
export const POSE = {
  nose: 0,
  mouthLeft: 9,
  mouthRight: 10,
  leftShoulder: 11,
  rightShoulder: 12,
  hands: [15, 16, 17, 18, 19, 20, 21, 22], // muñecas, meñiques, índices y pulgares
};

const MIN_FRAMES = 4;

export const EMPTY_SIGNAL = Object.freeze({ faceVisible: false, handAtMouth: false, moving: false, brushing: false });

/**
 * Convierte los puntos de MediaPipe (0..1) a píxeles, para que x e y usen la misma escala.
 * Devuelve null si no hay persona.
 */
export function frameFromPose(landmarks, width, height) {
  if (!landmarks || landmarks.length < 23) return null;
  const point = (i) => {
    const p = landmarks[i];
    return p ? { x: p.x * width, y: p.y * height, confidence: p.visibility ?? 1 } : null;
  };
  return {
    nose: point(POSE.nose),
    mouthLeft: point(POSE.mouthLeft),
    mouthRight: point(POSE.mouthRight),
    leftShoulder: point(POSE.leftShoulder),
    rightShoulder: point(POSE.rightShoulder),
    handPoints: POSE.hands.map(point).filter(Boolean),
  };
}

export class BrushingDetector {
  constructor({
    minConfidence = 0.5,
    nearMouth = 0.6, // anchos de hombros
    minTravel = 0.25, // recorrido mínimo de la mano en la ventana, en anchos de hombros
    motionWindowMs = 1200,
    verdictWindowMs = 1000,
    verdictShare = 0.6,
  } = {}) {
    Object.assign(this, { minConfidence, nearMouth, minTravel, motionWindowMs, verdictWindowMs, verdictShare });
    this.trail = [];
    this.verdicts = [];
  }

  reset() {
    this.trail = [];
    this.verdicts = [];
  }

  onFrame(frame, nowMs) {
    const signal = this.evaluate(frame, nowMs);
    this.verdicts.push({ at: nowMs, brushing: signal.handAtMouth && signal.moving });
    this.verdicts = this.verdicts.filter((v) => nowMs - v.at <= this.verdictWindowMs);
    const share = this.verdicts.filter((v) => v.brushing).length / this.verdicts.length;
    // Un solo cuadro con suerte nunca basta.
    const brushing = this.verdicts.length >= MIN_FRAMES && share >= this.verdictShare;
    return { ...signal, brushing };
  }

  evaluate(frame, nowMs) {
    const ok = (p) => (p && p.confidence >= this.minConfidence ? p : null);
    if (!frame) {
      this.trail = [];
      return { ...EMPTY_SIGNAL };
    }
    const left = ok(frame.leftShoulder);
    const right = ok(frame.rightShoulder);
    const mouth = [frame.mouthLeft, frame.mouthRight].map(ok).filter(Boolean);
    if (!left || !right || !mouth.length || !ok(frame.nose)) {
      this.trail = [];
      return { ...EMPTY_SIGNAL };
    }
    const scale = Math.hypot(right.x - left.x, right.y - left.y);
    if (scale < 20) {
      this.trail = [];
      return { ...EMPTY_SIGNAL };
    }
    const mouthX = mouth.reduce((sum, p) => sum + p.x, 0) / mouth.length;
    const mouthY = mouth.reduce((sum, p) => sum + p.y, 0) / mouth.length;

    let closest = null;
    let closestDistance = Infinity;
    for (const p of frame.handPoints.map(ok).filter(Boolean)) {
      const d = Math.hypot(p.x - mouthX, p.y - mouthY) / scale;
      if (d < closestDistance) {
        closest = p;
        closestDistance = d;
      }
    }
    if (!closest || closestDistance > this.nearMouth) {
      this.trail = [];
      return { faceVisible: true, handAtMouth: false, moving: false, brushing: false };
    }

    this.trail.push({ at: nowMs, x: (closest.x - mouthX) / scale, y: (closest.y - mouthY) / scale });
    this.trail = this.trail.filter((s) => nowMs - s.at <= this.motionWindowMs);
    let travel = 0;
    for (let i = 1; i < this.trail.length; i += 1) {
      travel += Math.hypot(this.trail[i].x - this.trail[i - 1].x, this.trail[i].y - this.trail[i - 1].y);
    }
    const moving = this.trail.length >= MIN_FRAMES && travel >= this.minTravel;
    return { faceVisible: true, handAtMouth: true, moving, brushing: false };
  }
}
