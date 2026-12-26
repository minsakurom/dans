# BLOCKFALL

Arcade 2D de supervivencia hecho con **Canvas API, JavaScript Vanilla, HTML5 y CSS3**, sin frameworks, sin dependencias y sin backend. Las piezas clásicas caen desde arriba, chocan entre sí y se apilan formando plataformas; tú corres, saltas y empujas columnas para sobrevivir y sumar puntos antes de que la torre te aplaste o colapse.

Todo el arte (personaje, bloques, fondo industrial, partículas y UI) es **original y procedural**: no se usa ningún recurso de franquicias existentes.

![Menú de inicio](docs/screenshots/01-menu-desktop.png)

## Cómo jugar

Abre [`index.html`](index.html) directamente en un navegador moderno (Chrome, Edge, Firefox, Safari). No hace falta servidor ni instalación: los scripts son clásicos y funcionan con `file://`.

También puedes servirlo con cualquier servidor estático, por ejemplo `npx serve .` o `python -m http.server`, aunque no es necesario.

### Abrir en el PC y en el teléfono (servidor local)

Para abrirlo desde el móvil en la misma red Wi-Fi, arranca el servidor estático incluido (solo usa módulos nativos de Node, sin dependencias):

```bash
node serve.mjs
```

Muestra las direcciones disponibles, por ejemplo:

```text
  En este PC:   http://localhost:8080/
  En el móvil:  http://192.168.1.50:8080/   (Wi-Fi)
```

Abre en el teléfono la dirección **En el móvil** (la del adaptador Wi-Fi/Ethernet real; se omiten adaptadores virtuales tipo WSL, Hyper-V o VirtualBox). El PC y el teléfono deben estar en la misma red Wi-Fi; si el PC usa los datos compartidos del teléfono, la IP del PC será la que muestre el servidor.

- Otro puerto: `PORT=8090 node serve.mjs` (en PowerShell: `$env:PORT=8090; node serve.mjs`).
- Solo acceso desde el propio PC: `HOST=127.0.0.1 node serve.mjs`.
- Si el teléfono no carga la página, permite **Node.js** en el Firewall de Windows (la primera vez Windows suele preguntar) y comprueba que ambos dispositivos están en la misma red.
- Detén el servidor con `Ctrl+C`. No publica nada en Internet: solo escucha en la red local.

La página también funciona sin servidor abriendo `index.html` directamente con `file://`.

### Controles

| Acción | Teclado | Táctil |
| --- | --- | --- |
| Moverse | `A` / `D` o `←` / `→` | Botones `◀` y `▶` |
| Saltar | `W`, `↑` o `Espacio` | Botón `SALTAR` |
| Empujar | `E` | Botón `EMPUJAR` |
| Pausa / reanudar | `P` o `Esc` | Botón `PAUSA` del HUD y `CONTINUAR` |
| Empezar / reiniciar | `Enter` | Botón `COMENZAR PARTIDA` / `JUGAR DE NUEVO` |
| Volver al menú | — | Botón `VOLVER AL INICIO` (en Game Over) |

- El salto es **variable**: si sueltas la tecla antes de tiempo, el salto se corta. Hay *coyote time* (0,09 s) y *jump buffer* (0,12 s) para que el control sea forgiving.
- `W` / `Espacio` / `Enter` respetan los botones enfocados (activación nativa del botón); el foco se libera tras cada clic.
- En pantallas estrechas o táctiles (`≤ 760 px` o puntero grueso) aparecen los botones táctiles y los paneles de menú, pausa y fin de partida ocupan toda la ventana.

## Mecánicas

- **Siete piezas clásicas** (`I`, `O`, `T`, `S`, `Z`, `J`, `L`) se generan con una bolsa de 7 para evitar rachas injustas. Cada una tiene su propia paleta.
- **Caída y apilado**: las piezas activas descienden por filas, chocan con el suelo y con lo ya fijado, y se acumulan como plataformas sobre las que puedes caminar y saltar. Las piezas activas no se bloquean entre sí mientras caen, pero sí se comprueba que no solapen al aparecer.
- **Empuje**: con `E` empujas **columnas verticales contiguas que estén apoyadas en el suelo**. Se mueven una celda en la dirección en la que miras si el destino está libre de bloques, piezas activas y del propio jugador. No hay empujes en cadena. Cada pieza puntúa una sola vez por empuje y hay una recarga de 0,24 s. El jugador no se desplaza solo al empujar.
- **Bloques temporales**: cada cuarta pieza es temporal. Conserva su color y se marca con franjas/borde ámbar (rojo cuando queda poco) y una barra de cuenta atrás. Al expirar, sus celdas desaparecen con fragmentos, ondas y sacudida. La duración inicial es 6,5 s y baja con la dificultad.
- **Dificultad progresiva**: hay 10 niveles, uno cada 18 s (`CALIBRACIÓN`, `RUTINA`, `TURNO`, `PRESIÓN`, `RIESGO`, `PELIGRO`, `CRÍTICO`, `SEVERO`, `EXTREMO`, `COLAPSO`). Con cada nivel la caída pasa de 0,44 a 0,13 s por fila, el spawn de 2,65 a 0,95 s y la vida temporal de 6,5 a 4,4 s. El HUD muestra nivel, nombre y barra de progreso; cada subida avisa con un toast.
- **Puntuación**:
  - Fijar una pieza: `+10 × nivel`.
  - Si es temporal: `+5 × nivel` extra.
  - Primer empuje de cada pieza: `+5`.
  - Supervivencia: `+2` por segundo.
- **Derrota**:
  - `crush`: una pieza en caída o recién fijada solapa al jugador (`APLASTADO POR UNA PIEZA`).
  - `topout`: no hay hueco para que aparezca una pieza o una pieza no cabe al fijarse (`LA TORRE COLAPSÓ · SIN ESPACIO ARRIBA`). La línea de colapso está en la fila 2 del tablero y avisa con el chip `TORRE AL LÍMITE`.
- **Récord local**: la mejor puntuación se guarda en `localStorage` con la clave `blockfall.best.v1` (con `try/catch` por si el almacenamiento no está disponible). Se muestra en el menú, en el HUD y en el panel de fin de partida con la insignia `★ ¡NUEVO RÉCORD!` cuando se supera.
- La partida se pausa automáticamente si la pestaña pierde visibilidad.

## Arquitectura

El código está dividido en módulos pequeños con responsabilidad única, cargados como scripts clásicos en este orden (ver `index.html`). Todos comparten el espacio de nombres `globalThis.Blockfall` (`BF`) mediante IIFEs en modo estricto; `game.js` es el único coordinador y expone `window.blockfallGame` para depuración y pruebas.

| Archivo | Responsabilidad |
| --- | --- |
| [`js/config.js`](js/config.js) | Constantes de diseño (`CONFIG`), paleta y formas de las 7 piezas (`PIECES`), curva de dificultad (`getDifficulty`) y formateadores de puntuación/tiempo. Datos puros, sin estado. |
| [`js/collision.js`](js/collision.js) | Primitivas geométricas: solape estricto de rectángulos, intersección con listas de sólidos y resolución de colisiones. |
| [`js/physics.js`](js/physics.js) | Integración con delta time: gravedad, aceleración/frenado (`approach`), velocidad de salto y subdivisión en subpasos (`forEachSubstep`). |
| [`js/input.js`](js/input.js) | `InputManager`: teclado (`KEY_ACTIONS`) y botones táctiles (`pointerdown`/`pointerup`) traducidos a acciones lógicas (`left`, `right`, `jump`, `push`, `pause`, `confirm`). |
| [`js/effects.js`](js/effects.js) | `Effects`: partículas, textos flotantes, ondas, flashes, sacudida y polvo; con límite de partículas y decaimiento temporal. |
| [`js/spawner.js`](js/spawner.js) | `Spawner`: bolsa de 7, cadencia según dificultad, rotaciones (`rotateMatrix`) y marcado de cada cuarta pieza como temporal. |
| [`js/blocks.js`](js/blocks.js) | `BlockSystem`: rejilla `32×18`, piezas activas, caída por pasos, fijación, apilado, colapso (topout), bloques temporales, empuje de columnas, guía de caída (ghost), colisiones contra el jugador y eventos. |
| [`js/player.js`](js/player.js) | `Player`: movimiento horizontal, salto variable, coyote time, jump buffer, colisiones con la rejilla (incluidas plataformas de bloques), empuje con `E` y eventos (`jump`, `land`, `step`, `pushFail`). |
| [`js/renderer.js`](js/renderer.js) | `Renderer`: dibujo Canvas con cámara lógica fija `960×600` (rejilla de 30 px), fondo industrial procedural, piezas con bisel pixel art, personaje animado, guía de caída, marcas temporales y efectos. Se adapta al tamaño CSS del canvas con `devicePixelRatio`. |
| [`js/ui.js`](js/ui.js) | `UIManager`: HUD, pantallas (inicio, pausa, game over), toasts, chip de peligro, desfile de piezas y enlace de botones con el juego. |
| [`js/game.js`](js/game.js) | `Game`: máquina de estados (`menu`, `playing`, `paused`, `gameover`), bucle `requestAnimationFrame` con delta time limitado a 50 ms y subpasos de 1/120 s, puntuación, récord y conexión entre todos los módulos. `boot()` arranca al cargar el DOM. |

Decisiones técnicas destacadas:

- **Sin ES modules** para que `index.html` funcione abriéndolo con doble clic (`file://`) sin bloqueos de CORS.
- **Delta time con subpasos**: `dt` se limita a 0,05 s por frame y la simulación se divide en pasos de 1/120 s (`MAX_STEP`) para evitar que el jugador o las piezas atraviesen bloques a bajos FPS. Las piezas activas se interpolan visualmente entre filas (`getVisualRow`).
- **Resolución lógica fija** de 960×600 (32×18 celdas de 30 px, suelo en `y = 540`) escalada por CSS; el render usa `devicePixelRatio` para que el pixel art se vea nítido.
- **Entrada robusta**: la limpieza de flancos de entrada ocurre en un bloque `finally` del bucle, de modo que un error de dibujo no deja teclas "pegadas". Al perder el foco o visibilidad se limpian las teclas y se pausa la partida.
- **Sin recursos externos**: ni fuentes, ni imágenes, ni audio, ni librerías. La UI usa pilas de fuentes del sistema y CSS; el juego se dibuja entero en Canvas.

## Pruebas

Requisitos: Node.js 22 o superior (probado con Node 24). No hay que instalar nada.

### Pruebas unitarias (35)

```bash
node --test tests/unit.test.js
```

Cubren configuración, geometría del tablero, curva de dificultad, formateadores, colisiones, física y subpasos, bolsa de 7, rotaciones, cadencia del spawner y piezas temporales, caída/fijación/apilado, topout por overflow y por spawn, bloques temporales, guía de caída, aviso de peligro, colisiones y empuje del jugador, y efectos. Resultado: **35/35 en verde**.

### Pruebas de extremo a extremo en navegador real (89 comprobaciones)

Los scripts de `tests/e2e/` manejan Chrome/Chromium mediante el protocolo CDP (WebSocket nativo de Node, sin dependencias) y comprueban la página real con entradas de teclado, ratón y botones táctiles:

- `e2e1.mjs` (26 comprobaciones): clic en `COMENZAR PARTIDA`, movimiento con `A`/`D`, salto con `Espacio`, empuje con `E`, pausa/reanudación con `P`, `Esc` y botones del HUD, y reinicio desde la pausa.
- `e2e2.mjs` (38): `Enter` para empezar, flechas y `W`, caída y fijación de piezas, apilado, guía de caída, pieza temporal (aviso, fijación, expiración), Game Over por `crush` y por `topout`, récord e insignia, persistencia en `localStorage` tras recargar, `JUGAR DE NUEVO`, `VOLVER AL INICIO`, y que una puntuación menor no rompe el récord.
- `e2e3.mjs` (25): vistas 1280×900, 1024×640, 390×844 y 360×640 sin scroll horizontal ni desbordes; menú, pausa y Game Over a pantalla completa en móvil; botones táctiles `◀`, `▶`, `EMPUJAR` y `SALTAR` mantenidos con puntero real; botones del HUD y `CONTINUAR` en móvil.

Resultado: **26/26 + 38/38 + 25/25**, con **0 errores de consola**. Las capturas de `docs/screenshots/` las generan estos scripts.

Para ejecutarlas:

1. Lanza Chrome (o Edge) con depuración remota y el `index.html` abierto:

   ```powershell
   & "C:\Program Files\Google\Chrome\Application\chrome.exe" `
     --remote-debugging-port=9333 `
     --user-data-dir="$env:TEMP\blockfall-chrome-profile" `
     --window-size=1280,900 --allow-file-access-from-files `
     "file:///C:/Users/User/.t3/projects/dans/blockfall/index.html"
   ```

   (Chrome exige un `--user-data-dir` no predeterminado para permitir el puerto de depuración. En Linux/macOS usa la ruta equivalente a `index.html`.)

2. Con esa ventana abierta, ejecuta desde `blockfall/`:

   ```bash
   node tests/e2e/e2e1.mjs
   node tests/e2e/e2e2.mjs
   node tests/e2e/e2e3.mjs
   ```

   `tests/e2e/cdp.mjs` contiene el cliente CDP compartido (conexión al puerto 9333, evaluación, teclado, clic, viewport y capturas). Los scripts asumen el puerto 9333 y una pestaña con URL `file:`; si quieres probar en otro navegador basado en Chromium, abre la misma URL con ese puerto. Los scripts escriben el récord en el perfil temporal de pruebas y sobrescriben las capturas de `docs/screenshots/`.

> Nota: las pruebas E2E se han ejecutado en Windows con Chrome en modo headless (`--headless=new`) usando el mismo puerto y perfil.

## Capturas

| | |
| --- | --- |
| ![Menú de inicio](docs/screenshots/01-menu-desktop.png) | ![Partida](docs/screenshots/03-gameplay.png) |
| Menú de inicio (escritorio) | Partida en curso |
| ![Pausa](docs/screenshots/04-paused.png) | ![Bloque temporal](docs/screenshots/05-gameplay-temp.png) |
| Pausa | Bloque temporal recién fijado |
| ![Expiración temporal](docs/screenshots/06-temp-expire.png) | ![Game Over por aplastamiento](docs/screenshots/07-gameover-crush.png) |
| Expiración de un bloque temporal | Game Over por aplastamiento |
| ![Game Over por colapso](docs/screenshots/08-gameover-topout.png) | ![Menú con récord](docs/screenshots/09-menu-record.png) |
| Game Over por colapso con nuevo récord | Menú con récord guardado |
| ![Móvil: menú](docs/screenshots/10-mobile-menu.png) | ![Móvil: partida](docs/screenshots/11-mobile-gameplay.png) |
| Móvil 390×844: menú | Móvil 390×844: partida y controles táctiles |
| ![Móvil: Game Over](docs/screenshots/12-mobile-gameover.png) | ![Móvil: pausa](docs/screenshots/14-mobile-paused.png) |
| Móvil: Game Over | Móvil: pausa |
| ![Portátil 1024×640](docs/screenshots/13-laptop-1024.png) | ![Móvil pequeño 360×640](docs/screenshots/15-mobile-small.png) |
| Portátil 1024×640 | Móvil pequeño 360×640 |

## Estructura del proyecto

```text
blockfall/
├── index.html            Estructura DOM (HUD, canvas, overlays, controles)
├── favicon.svg           Icono original de bloques
├── serve.mjs             Servidor estático local opcional (Node nativo) para PC y móvil
├── css/
│   └── styles.css        Estética pixel art arcade, animaciones y responsive
├── js/                   Módulos del juego (ver tabla de arquitectura)
├── tests/
│   ├── unit.test.js      Pruebas unitarias con node:test (35)
│   └── e2e/              Pruebas E2E por CDP (89 comprobaciones) + cdp.mjs
└── docs/
    └── screenshots/      Capturas generadas por las pruebas E2E
```

---

BLOCKFALL · V1.0 — proyecto autocontenido dentro de `blockfall/`; no modifica ni depende del resto del repositorio.
