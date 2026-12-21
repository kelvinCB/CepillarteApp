# CepillarteApp

Una web app hecha con React + Vite para guiar una rutina de cepillado por fases, con temporizador visual y música retro generada en el navegador.

- 40 segundos de preparación
- 18 intervalos de cepillado de 8 segundos
- 40 segundos de descanso
- 3 intervalos finales de 8 segundos
- música retro, avisos de transición y celebración final

## Scripts

```bash
npm install
npm run dev
npm run build
npm run preview
```

## Stack

- React
- Vite
- lucide-react
- Web Audio API

## Nota

No utiliza archivos de audio externos. Todo el sonido se sintetiza en el navegador.

## Alarma diaria con cámara (app Android)

CepillarteApp también se instala como app Android (Capacitor) y puede obligarte a cepillarte dos veces al día:

- **Alarma diaria:** se activa en "Alarma diaria" (por defecto 08:00 y 21:30). Suena aunque la app esté cerrada y vuelve a sonar cada 5 minutos durante una hora hasta que completes la rutina.
- **Cámara en vivo:** con un turno pendiente la cámara frontal es obligatoria. Las tandas de cepillado solo avanzan mientras la cámara te ve con una mano en la boca moviéndose. Si dejas de cepillarte, la app pita y el reloj se detiene.
- **Privacidad:** las imágenes se analizan en el teléfono con MediaPipe y se descartan; no se guardan ni se envían. El modelo de pose se descarga de Google la primera vez.
- **Escape de seguridad:** un turno deja de contar como pendiente 3 horas después de su hora.

Compilar la app Android (necesita Node 24+ y Android Studio):

```bash
npm install
npm run android        # build web + cap sync
npx cap open android   # abre el proyecto en Android Studio
```

Pruebas: `npm test`.
