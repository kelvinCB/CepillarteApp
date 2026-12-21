// Horarios de la alarma de cepillado. Todo se guarda solo en el teléfono.

export const MINUTE = 60_000;
export const DEFAULT_CONFIG = Object.freeze({ enabled: false, morning: 8 * 60, night: 21 * 60 + 30 });

/** La alarma insiste cada 5 minutos durante 1 hora después de cada turno. */
export const NAG_EVERY_MS = 5 * MINUTE;
export const NAG_COUNT = 12;

/** Escape de seguridad: un turno deja de contar como pendiente 3 horas después. */
export const DUE_WINDOW_MS = 3 * 60 * MINUTE;

/** Días por adelantado que se programan (Android limita cuántas alarmas tiene una app). */
export const DAYS_AHEAD = 3;

const STORAGE_KEY = 'cepillarte.alarma.v1';

export function slotMinutes(config) {
  return [...new Set([config.morning, config.night])].sort((a, b) => a - b);
}

/** Inicio (epoch ms, hora local) de cada turno desde ayer hasta `days` días después de hoy. */
export function slotStarts(nowMs, config, days = DAYS_AHEAD) {
  const today = new Date(nowMs);
  today.setHours(0, 0, 0, 0);
  const starts = [];
  for (let offset = -1; offset <= days; offset += 1) {
    for (const minute of slotMinutes(config)) {
      const d = new Date(today);
      d.setDate(d.getDate() + offset);
      d.setHours(Math.floor(minute / 60), minute % 60, 0, 0);
      starts.push(d.getTime());
    }
  }
  return starts.sort((a, b) => a - b);
}

/** El turno pendiente ahora mismo, o null. Un turno está pendiente desde su hora hasta que se completa o pasan 3 horas. */
export function dueSlot(nowMs, config, lastDoneSlot = 0) {
  if (!config.enabled) return null;
  const pending = slotStarts(nowMs, config, 0)
    .filter((start) => start <= nowMs && nowMs - start < DUE_WINDOW_MS && start > lastDoneSlot);
  return pending.length ? pending[pending.length - 1] : null;
}

/** El próximo turno que todavía no empieza. */
export function nextSlot(nowMs, config) {
  return slotStarts(nowMs, config).find((start) => start > nowMs) ?? null;
}

/** Las notificaciones a programar: la alarma de cada turno y sus repeticiones, salvo los turnos ya hechos. */
export function plannedAlarms(nowMs, config, lastDoneSlot = 0, days = DAYS_AHEAD) {
  if (!config.enabled) return [];
  const alarms = [];
  for (const start of slotStarts(nowMs, config, days)) {
    if (start <= lastDoneSlot) continue;
    for (let k = 0; k <= NAG_COUNT; k += 1) {
      const at = start + k * NAG_EVERY_MS;
      if (at > nowMs) alarms.push({ at, slot: start, repeat: k });
    }
  }
  return alarms.map((alarm, index) => ({ ...alarm, id: index + 1 }));
}

export function loadState(storage = globalThis.localStorage) {
  try {
    const raw = JSON.parse(storage?.getItem(STORAGE_KEY) ?? 'null');
    return {
      config: { ...DEFAULT_CONFIG, ...(raw?.config ?? {}) },
      lastDoneSlot: Number(raw?.lastDoneSlot) || 0,
    };
  } catch {
    return { config: { ...DEFAULT_CONFIG }, lastDoneSlot: 0 };
  }
}

export function saveState(state, storage = globalThis.localStorage) {
  storage?.setItem(STORAGE_KEY, JSON.stringify(state));
}

export const formatMinute = (minute) => `${String(Math.floor(minute / 60)).padStart(2, '0')}:${String(minute % 60).padStart(2, '0')}`;
export const parseMinute = (text) => {
  const [h, m] = String(text).split(':').map(Number);
  return Number.isFinite(h) && Number.isFinite(m) ? h * 60 + m : null;
};
