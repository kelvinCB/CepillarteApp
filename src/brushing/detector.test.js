import { describe, expect, it } from 'vitest';
import { BrushingDetector, frameFromPose } from './detector';

const point = (x, y) => ({ x, y, confidence: 0.9 });
// Cara arriba al centro de un cuadro de 480x640, hombros a 200 px.
const frame = (hand) => ({
  nose: point(240, 200),
  mouthLeft: point(225, 240),
  mouthRight: point(255, 240),
  leftShoulder: point(140, 330),
  rightShoulder: point(340, 330),
  handPoints: hand ? [hand] : [],
});

// 15 cuadros por segundo.
const run = (detector, seconds, hand) => {
  let last;
  for (let i = 0; i < seconds * 15; i += 1) last = detector.onFrame(frame(hand(i)), i * 66);
  return last;
};

describe('BrushingDetector', () => {
  it('cuenta como cepillado una mano en vaivén en la boca', () => {
    const signal = run(new BrushingDetector(), 3, (i) => point(i % 2 ? 260 : 230, 245));
    expect(signal).toMatchObject({ faceVisible: true, handAtMouth: true, brushing: true });
  });

  it('una mano quieta en la boca no es cepillado', () => {
    const signal = run(new BrushingDetector(), 3, () => point(245, 245));
    expect(signal.handAtMouth).toBe(true);
    expect(signal.brushing).toBe(false);
  });

  it('una mano moviéndose lejos de la boca no es cepillado', () => {
    const signal = run(new BrushingDetector(), 3, (i) => point(i % 2 ? 140 : 100, 560));
    expect(signal.faceVisible).toBe(true);
    expect(signal.handAtMouth).toBe(false);
    expect(signal.brushing).toBe(false);
  });

  it('sin persona no hay cepillado', () => {
    const detector = new BrushingDetector();
    let signal;
    for (let i = 0; i < 30; i += 1) signal = detector.onFrame(null, i * 66);
    expect(signal).toMatchObject({ faceVisible: false, brushing: false });
  });

  it('deja de ver cepillado poco después de que la mano se va', () => {
    const detector = new BrushingDetector();
    run(detector, 3, (i) => point(i % 2 ? 260 : 230, 245));
    let signal;
    for (let i = 45; i < 75; i += 1) signal = detector.onFrame(frame(null), i * 66);
    expect(signal.brushing).toBe(false);
  });

  it('convierte los puntos de MediaPipe a píxeles', () => {
    const landmarks = Array.from({ length: 33 }, () => ({ x: 0.5, y: 0.25, visibility: 0.8 }));
    const converted = frameFromPose(landmarks, 400, 800);
    expect(converted.nose).toEqual({ x: 200, y: 200, confidence: 0.8 });
    expect(converted.handPoints).toHaveLength(8);
    expect(frameFromPose(undefined, 400, 800)).toBeNull();
  });
});
