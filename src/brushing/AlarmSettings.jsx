import { useEffect, useState } from 'react';
import { AlarmClock } from 'lucide-react';
import { formatMinute, parseMinute } from './schedule';
import { ensureAlarmPermissions, isNativeApp, openExactAlarmSetting } from './notifications';

/** Activa la alarma de cepillado y elige sus dos horas. Con un turno pendiente no se puede cambiar. */
export default function AlarmSettings({ config, due, onChange }) {
  const [open, setOpen] = useState(false);
  const [permissions, setPermissions] = useState(null);
  const native = isNativeApp();

  useEffect(() => {
    if (!open || !native || !config.enabled) return undefined;
    let active = true;
    ensureAlarmPermissions().then((result) => { if (active) setPermissions(result); });
    return () => { active = false; };
  }, [open, native, config.enabled]);

  const setTime = (key) => (event) => {
    const minute = parseMinute(event.target.value);
    if (minute !== null) onChange({ ...config, [key]: minute });
  };

  return <section className="alarm-settings" aria-label="Alarma diaria">
    <button type="button" className="alarm-settings-toggle" onClick={() => setOpen((value) => !value)} aria-expanded={open}>
      <AlarmClock size={18} />
      <span>Alarma diaria: {config.enabled ? `${formatMinute(config.morning)} y ${formatMinute(config.night)}` : 'apagada'}</span>
    </button>
    {open && <div className="alarm-settings-body">
      <label className="alarm-row">
        <input type="checkbox" checked={config.enabled} disabled={due} onChange={(event) => onChange({ ...config, enabled: event.target.checked })} />
        <span>Obligarme a cepillarme dos veces al día</span>
      </label>
      <label className="alarm-row"><span>Mañana</span><input type="time" value={formatMinute(config.morning)} disabled={due} onChange={setTime('morning')} /></label>
      <label className="alarm-row"><span>Noche</span><input type="time" value={formatMinute(config.night)} disabled={due} onChange={setTime('night')} /></label>
      {due && <p className="alarm-note">Tienes un cepillado pendiente. Termínalo para poder cambiar esto.</p>}
      {!native && <p className="alarm-note">En el navegador solo suena con la app abierta. Instala la app de Android para que suene aunque esté cerrada.</p>}
      {native && config.enabled && permissions && !permissions.notifications && <p className="alarm-note">Permite las notificaciones de Cepillarte en Ajustes para que la alarma pueda sonar.</p>}
      {native && config.enabled && permissions && !permissions.exact && <button type="button" className="btn secondary-btn" onClick={openExactAlarmSetting}>Permitir alarmas a la hora exacta</button>}
    </div>}
  </section>;
}
