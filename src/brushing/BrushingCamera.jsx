import { useEffect, useRef, useState } from 'react';
import { BrushingDetector, EMPTY_SIGNAL, frameFromPose } from './detector';

// Los archivos del motor se sirven desde la propia app. El modelo de pose se descarga de
// Google la primera vez (unos pocos MB). Las imágenes de la cámara nunca salen del teléfono:
// se analizan en memoria y se descartan.
const WASM_PATH = `${import.meta.env.BASE_URL}mediapipe`;
const MODEL_URL = 'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task';
const FRAME_INTERVAL_MS = 80;

const STATUS_TEXT = {
  loading: 'Encendiendo la cámara…',
  noFace: 'Muéstrame tu cara y tus hombros',
  noHand: 'Lleva el cepillo a la boca',
  still: '¡Muévelo! Sigue cepillando',
  brushing: 'Así, sigue cepillando',
};

/** Cámara frontal en vivo que avisa, con `onSignal`, si ve a la persona cepillándose. */
export default function BrushingCamera({ onSignal }) {
  const videoRef = useRef(null);
  const onSignalRef = useRef(onSignal);
  const [status, setStatus] = useState('loading');
  const [error, setError] = useState(null);

  useEffect(() => { onSignalRef.current = onSignal; }, [onSignal]);

  useEffect(() => {
    let cancelled = false;
    let stream = null;
    let landmarker = null;
    let frame = 0;
    let lastRun = 0;
    const detector = new BrushingDetector();

    const report = (signal) => {
      onSignalRef.current?.(signal);
      setStatus(!signal.faceVisible ? 'noFace' : !signal.handAtMouth ? 'noHand' : !signal.brushing ? 'still' : 'brushing');
    };

    const loop = () => {
      if (cancelled) return;
      frame = requestAnimationFrame(loop);
      const video = videoRef.current;
      const now = performance.now();
      if (!video || !landmarker || video.readyState < 2 || now - lastRun < FRAME_INTERVAL_MS) return;
      lastRun = now;
      try {
        const result = landmarker.detectForVideo(video, now);
        const pose = frameFromPose(result.landmarks?.[0], video.videoWidth, video.videoHeight);
        report(detector.onFrame(pose, now));
      } catch {
        report(detector.onFrame(null, now));
      }
    };

    (async () => {
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: { ideal: 640 } }, audio: false });
        if (cancelled) return;
        videoRef.current.srcObject = stream;
        await videoRef.current.play();
        const { FilesetResolver, PoseLandmarker } = await import('@mediapipe/tasks-vision');
        const files = await FilesetResolver.forVisionTasks(WASM_PATH);
        landmarker = await PoseLandmarker.createFromOptions(files, {
          baseOptions: { modelAssetPath: MODEL_URL, delegate: 'GPU' },
          runningMode: 'VIDEO',
          numPoses: 1,
        });
        if (cancelled) return;
        report(EMPTY_SIGNAL);
        loop();
      } catch (cause) {
        if (!cancelled) {
          setError(cause?.name === 'NotAllowedError'
            ? 'Necesito permiso para usar la cámara.'
            : 'No pude encender la cámara o cargar el detector. Revisa la conexión y vuelve a abrir la app.');
          onSignalRef.current?.(EMPTY_SIGNAL);
        }
      }
    })();

    return () => {
      cancelled = true;
      cancelAnimationFrame(frame);
      stream?.getTracks().forEach((track) => track.stop());
      landmarker?.close();
    };
  }, []);

  return <section className={`camera-panel camera-${status}`} aria-label="Cámara de cepillado">
    <video ref={videoRef} className="camera-video" playsInline muted />
    <div className="camera-status">{error ?? STATUS_TEXT[status]}</div>
  </section>;
}
