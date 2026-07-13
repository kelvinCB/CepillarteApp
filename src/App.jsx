import { useEffect, useMemo, useRef, useState } from 'react';
import { Brush, Coffee, Pause, Play, Rocket, RotateCcw, Sparkles, Trophy, Volume2, VolumeX } from 'lucide-react';
import './App.css';

const INITIAL_TIME = 40;
const MUSIC_INTERVAL_MS = 4300;
const CONFETTI_COLORS = ['#ff6b6b', '#4ecdc4', '#60a5fa', '#f59e0b', '#a78bfa'];
const formatTime = (seconds) => `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`;

const PHASES = {
  preparation: { label: 'Preparación', icon: Sparkles, accent: '#60a5fa', message: 'Alístate. Respira y prepárate para arrancar fuerte.' },
  work: { label: 'Fase cepillado', icon: Brush, accent: '#818cf8', message: 'Dale con ritmo. Ocho segundos de enfoque total.' },
  break: { label: 'Descanso', icon: Coffee, accent: '#2dd4bf', message: 'Baja revoluciones y vuelve con energía.' },
  finalWork: { label: 'Fase final', icon: Rocket, accent: '#fb923c', message: 'Último empuje. Ya casi lo logras.' },
  completed: { label: 'Sesión completada', icon: Trophy, accent: '#4ade80', message: '¡Excelente trabajo! Tu rutina quedó completa.' },
};

export default function TimerApp() {
  const [isRunning, setIsRunning] = useState(false);
  const [timeLeft, setTimeLeft] = useState(INITIAL_TIME);
  const [currentIteration, setCurrentIteration] = useState(1);
  const [phase, setPhase] = useState('preparation');
  const [confetti, setConfetti] = useState([]);
  const [isMusicPlaying, setIsMusicPlaying] = useState(true);
  const audioContextRef = useRef(null);
  const musicNodesRef = useRef([]);

  const phaseMeta = useMemo(() => PHASES[phase] ?? PHASES.preparation, [phase]);
  const PhaseIcon = phaseMeta.icon;

  const initAudio = () => {
    if (!audioContextRef.current) {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (AudioCtx) audioContextRef.current = new AudioCtx();
    }
    if (audioContextRef.current?.state === 'suspended') audioContextRef.current.resume();
  };

  const playTone = (frequency, duration = 0.3, type = 'sine', volume = 0.3, delay = 0) => {
    initAudio();
    const ctx = audioContextRef.current;
    if (!ctx) return null;
    try {
      const oscillator = ctx.createOscillator();
      const gain = ctx.createGain();
      const startTime = ctx.currentTime + delay;
      oscillator.connect(gain);
      gain.connect(ctx.destination);
      oscillator.frequency.value = frequency;
      oscillator.type = type;
      gain.gain.setValueAtTime(volume, startTime);
      gain.gain.exponentialRampToValueAtTime(0.01, startTime + duration);
      oscillator.start(startTime);
      oscillator.stop(startTime + duration);
      return oscillator;
    } catch {
      return null;
    }
  };

  const playBeep = () => playTone(880, 0.35, 'sine', 0.45);
  const playCompletionSound = () => [523, 659, 784, 1047].forEach((note, index) => playTone(note, index === 3 ? 0.4 : 0.15, 'square', 0.25, index * 0.15));

  const stopBackgroundMusic = () => {
    musicNodesRef.current.forEach((node) => {
      try { node.stop(); } catch { /* El nodo puede haber terminado. */ }
    });
    musicNodesRef.current = [];
  };

  const playBackgroundMusic = () => {
    const melody = [523, 659, 784, 1047, 784, 659, 523, 659, 784, 1047, 784, 659, 587, 740, 880, 1175, 880, 740, 523, 659, 784, 1047, 784, 659];
    melody.forEach((note, index) => {
      const oscillator = playTone(note, 0.17, 'square', 0.055, index * 0.18);
      if (oscillator) musicNodesRef.current.push(oscillator);
    });
  };

  const createConfetti = () => setConfetti(Array.from({ length: 80 }, (_, id) => ({
    id,
    left: Math.random() * 100,
    delay: Math.random() * 0.5,
    duration: 2 + Math.random() * 2.5,
    color: CONFETTI_COLORS[Math.floor(Math.random() * CONFETTI_COLORS.length)],
  })));

  useEffect(() => {
    if (!isRunning || phase === 'completed') return undefined;
    const timeout = setTimeout(() => {
      if (timeLeft > 1) {
        setTimeLeft((value) => value - 1);
        return;
      }
      playBeep();
      if (phase === 'preparation') { setPhase('work'); setCurrentIteration(1); setTimeLeft(8); return; }
      if (phase === 'work' && currentIteration < 18) { setCurrentIteration((value) => value + 1); setTimeLeft(8); return; }
      if (phase === 'work') { setPhase('break'); setCurrentIteration(1); setTimeLeft(40); return; }
      if (phase === 'break') { setPhase('finalWork'); setCurrentIteration(1); setTimeLeft(8); return; }
      if (phase === 'finalWork' && currentIteration < 3) { setCurrentIteration((value) => value + 1); setTimeLeft(8); return; }
      playCompletionSound();
      setPhase('completed');
      setIsRunning(false);
      createConfetti();
      setTimeLeft(0);
    }, 1000);
    return () => clearTimeout(timeout);
    // Las funciones de sonido solo usan refs estables; incluirlas reiniciaría el intervalo cada render.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isRunning, phase, currentIteration, timeLeft]);

  useEffect(() => {
    if (!isRunning || phase === 'completed' || !isMusicPlaying) return undefined;
    playBackgroundMusic();
    const interval = setInterval(playBackgroundMusic, MUSIC_INTERVAL_MS);
    return () => clearInterval(interval);
    // La melodía usa referencias de audio estables y no debe recrear el ciclo al renderizar.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isRunning, phase, isMusicPlaying]);

  useEffect(() => () => {
    musicNodesRef.current.forEach((node) => {
      try { node.stop(); } catch { /* El nodo puede haber terminado. */ }
    });
  }, []);

  const handleStartPause = () => { initAudio(); setIsRunning((value) => !value); };
  const handleMusicToggle = () => {
    initAudio();
    setIsMusicPlaying((value) => {
      if (value) stopBackgroundMusic();
      return !value;
    });
  };
  const handleReset = () => {
    setIsRunning(false);
    setTimeLeft(INITIAL_TIME);
    setCurrentIteration(1);
    setPhase('preparation');
    setConfetti([]);
  };

  const totalIterations = phase === 'work' ? 18 : phase === 'finalWork' ? 3 : 1;
  const progress = phase === 'completed' ? 100 : ((phase === 'preparation' || phase === 'break' ? 40 : 8) - timeLeft) / (phase === 'preparation' || phase === 'break' ? 40 : 8) * 100;

  if (phase === 'completed') {
    return <div className="screen complete-screen premium-screen">
      {confetti.map((item) => <span key={item.id} className="confetti-dot" style={{ left: `${item.left}%`, animationDelay: `${item.delay}s`, animationDuration: `${item.duration}s`, backgroundColor: item.color }} />)}
      <main className="success-card glass-card">
        <Trophy size={54} className="trophy-icon" />
        <div className="pill success-pill">Rutina finalizada</div>
        <h1>¡Lo lograste!</h1>
        <p>{phaseMeta.message}</p>
        <button type="button" onClick={handleReset} className="btn success-btn"><RotateCcw size={20} />Nueva sesión</button>
      </main>
    </div>;
  }

  return <div className="screen app-screen premium-screen">
    <div className="floating-orb orb-blue" />
    <div className="floating-orb orb-purple" />
    <main className="card app-card-simple premium-card glass-card">
      <div className="header-block">
        <div>
          <div className="pill brand-pill">Cepillarte</div>
          <h1>Tu rutina comienza aquí</h1>
          <p className="subheadline">Todo listo en una sola pantalla.</p>
        </div>
        <div className="header-actions">
          <a className="spotify-link" href="https://open.spotify.com/" aria-label="Abrir Spotify">
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <circle cx="12" cy="12" r="12" fill="currentColor" />
              <path d="M6.2 9.4c4.1-1.15 8.3-.62 11.55 1.02M6.75 12.25c3.45-.88 6.9-.44 9.62.87M7.3 14.95c2.7-.62 5.35-.3 7.45.68" />
            </svg>
            <span>Spotify</span>
          </a>
          <button type="button" onClick={handleMusicToggle} className="icon-toggle" title={isMusicPlaying ? 'Pausar música de fondo' : 'Activar música de fondo'} aria-label={isMusicPlaying ? 'Pausar música de fondo' : 'Activar música de fondo'} aria-pressed={isMusicPlaying}>
            {isMusicPlaying ? <Volume2 size={21} className="sound-icon" /> : <VolumeX size={21} className="mute-icon" />}
            <span>{isMusicPlaying ? 'Música' : 'Sin música'}</span>
          </button>
        </div>
      </div>
      <section className="hero-panel" aria-label="Temporizador">
        <div className="phase-chip" style={{ color: phaseMeta.accent, borderColor: `${phaseMeta.accent}66` }}><PhaseIcon size={16} />{phaseMeta.label}</div>
        <div className={`timer-orb ${isRunning ? 'running' : ''}`}>
          <div className="timer-orb-ring" style={{ background: `conic-gradient(${phaseMeta.accent} ${progress}%, rgba(255,255,255,.13) 0)` }}>
            <div className="timer-orb-core"><div className="timer-text">{formatTime(timeLeft)}</div><div className="timer-subtext">restante</div></div>
          </div>
        </div>
        <p className="phase-message">{phaseMeta.message}</p>
      </section>
      <section className="status-grid" aria-label="Estado de la rutina">
        <div className="premium-status"><span>Fase</span><strong>{phaseMeta.label}</strong></div>
        <div className="premium-status"><span>Progreso</span><strong>{totalIterations === 1 ? 'Fase única' : `${currentIteration} / ${totalIterations}`}</strong></div>
      </section>
      <section className="phase-section" aria-label="Progreso de fase">
        <div className="phase-meta-row"><span>{totalIterations === 1 ? 'Avance de la fase' : `Iteración ${currentIteration} de ${totalIterations}`}</span><span className="phase-percent">{Math.round(progress)}%</span></div>
        <div className="progress-bar-bg"><div className="progress-bar-fill" style={{ width: `${progress}%`, background: phaseMeta.accent }} /></div>
      </section>
      <div className="premium-buttons">
        <button type="button" onClick={handleStartPause} className="btn" style={{ background: phaseMeta.accent }}>{isRunning ? <><Pause size={20} />Pausar</> : <><Play size={20} />Iniciar rutina</>}</button>
        <button type="button" onClick={handleReset} className="btn secondary-btn"><RotateCcw size={20} />Reiniciar</button>
      </div>
    </main>
  </div>;
}
