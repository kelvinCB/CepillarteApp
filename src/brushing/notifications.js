// Alarmas del sistema con Capacitor Local Notifications. En el navegador no hacen nada:
// solo la app Android instalada puede sonar con la app cerrada.
import { Capacitor } from '@capacitor/core';
import { LocalNotifications } from '@capacitor/local-notifications';
import { plannedAlarms } from './schedule';

const CHANNEL_ID = 'cepillado-alarma';

export const isNativeApp = () => Capacitor.isNativePlatform();

export async function ensureAlarmPermissions() {
  if (!isNativeApp()) return { notifications: false, exact: false };
  let { display } = await LocalNotifications.checkPermissions();
  if (display !== 'granted') ({ display } = await LocalNotifications.requestPermissions());
  let exact = true;
  try {
    const setting = await LocalNotifications.checkExactNotificationSetting();
    exact = setting.exact_alarm === 'granted';
  } catch {
    // Android 11 o menos: no hace falta permiso de alarma exacta.
  }
  return { notifications: display === 'granted', exact };
}

/** Abre el ajuste de Android para permitir alarmas exactas. */
export async function openExactAlarmSetting() {
  if (!isNativeApp()) return;
  try {
    await LocalNotifications.changeExactNotificationSetting();
  } catch {
    // No disponible en esta versión de Android.
  }
}

/** Borra todas las alarmas pendientes y programa de nuevo las de los próximos días. */
export async function rescheduleAlarms(nowMs, config, lastDoneSlot) {
  if (!isNativeApp()) return 0;
  const pending = await LocalNotifications.getPending();
  if (pending.notifications.length) {
    await LocalNotifications.cancel({ notifications: pending.notifications.map(({ id }) => ({ id })) });
  }
  const alarms = plannedAlarms(nowMs, config, lastDoneSlot);
  if (!alarms.length) return 0;
  await LocalNotifications.createChannel({
    id: CHANNEL_ID,
    name: 'Alarma de cepillado',
    description: 'Suena por la mañana y por la noche hasta que completas la rutina frente a la cámara.',
    importance: 5,
    visibility: 1,
    vibration: true,
  });
  await LocalNotifications.schedule({
    notifications: alarms.map(({ id, at, repeat }) => ({
      id,
      channelId: CHANNEL_ID,
      title: repeat === 0 ? 'Hora de cepillarte' : 'Todavía no te has cepillado',
      body: 'Abre Cepillarte y completa la rutina frente a la cámara para apagar la alarma.',
      schedule: { at: new Date(at), allowWhileIdle: true },
      ongoing: true,
      autoCancel: true,
    })),
  });
  return alarms.length;
}
