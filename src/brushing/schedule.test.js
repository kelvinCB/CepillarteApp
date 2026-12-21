import { describe, expect, it } from 'vitest';
import { DEFAULT_CONFIG, DUE_WINDOW_MS, NAG_COUNT, dueSlot, loadState, nextSlot, parseMinute, plannedAlarms, saveState } from './schedule';

const at = (day, hour, minute = 0) => new Date(2026, 11, day, hour, minute).getTime();
const config = { ...DEFAULT_CONFIG, enabled: true };

describe('turnos', () => {
  it('el próximo turno después de la madrugada es el de la mañana', () => {
    expect(nextSlot(at(21, 6, 15), config)).toBe(at(21, 8));
  });

  it('después de la noche pasa a la mañana siguiente', () => {
    expect(nextSlot(at(21, 22), config)).toBe(at(22, 8));
  });

  it('un turno queda pendiente desde su hora hasta que se completa', () => {
    expect(dueSlot(at(21, 7, 59), config)).toBeNull();
    expect(dueSlot(at(21, 8, 30), config)).toBe(at(21, 8));
    expect(dueSlot(at(21, 8, 30), config, at(21, 8))).toBeNull();
  });

  it('el turno de la noche sigue pendiente pasada la medianoche', () => {
    expect(dueSlot(at(22, 0, 15), config)).toBe(at(21, 21, 30));
  });

  it('deja de estar pendiente pasado el escape de seguridad', () => {
    expect(dueSlot(at(21, 8) + DUE_WINDOW_MS, config)).toBeNull();
  });

  it('apagada, nada queda pendiente ni se programa', () => {
    const off = { ...config, enabled: false };
    expect(dueSlot(at(21, 8, 30), off)).toBeNull();
    expect(plannedAlarms(at(21, 8, 30), off)).toEqual([]);
  });
});

describe('alarmas programadas', () => {
  it('cada turno suena y luego insiste cada 5 minutos', () => {
    const alarms = plannedAlarms(at(21, 7), config, 0, 0);
    const morning = alarms.filter((alarm) => alarm.slot === at(21, 8));
    expect(morning).toHaveLength(NAG_COUNT + 1);
    expect(morning[1].at - morning[0].at).toBe(5 * 60_000);
    expect(new Set(alarms.map((alarm) => alarm.id)).size).toBe(alarms.length);
  });

  it('completar un turno quita sus repeticiones', () => {
    const alarms = plannedAlarms(at(21, 8, 20), config, at(21, 8), 0);
    expect(alarms.some((alarm) => alarm.slot === at(21, 8))).toBe(false);
    expect(alarms[0].slot).toBe(at(21, 21, 30));
  });

  it('no programa alarmas en el pasado', () => {
    const now = at(21, 8, 20);
    expect(plannedAlarms(now, config).every((alarm) => alarm.at > now)).toBe(true);
  });
});

describe('guardado', () => {
  it('guarda y lee la configuración', () => {
    const store = new Map();
    const storage = { getItem: (k) => store.get(k) ?? null, setItem: (k, v) => store.set(k, v) };
    saveState({ config: { ...config, morning: parseMinute('07:15') }, lastDoneSlot: 5 }, storage);
    expect(loadState(storage)).toEqual({ config: { ...config, morning: 435 }, lastDoneSlot: 5 });
  });
});
