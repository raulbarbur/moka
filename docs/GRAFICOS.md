# Graficos en Moka (version 1.1)

Un programa Moka puede abrir una ventana, dibujar, y leer mouse, teclado
y botones. Funciona igual en la app (escritorio y Android) y en el
playground web. La CLI no dibuja: avisa y la ventana queda cerrada, asi
un bucle con `ventana_abierta()` termina.

## Convenciones

- Origen (0, 0) arriba a la izquierda; x crece a la derecha, y hacia abajo.
- Todo son enteros, en pixeles de la ventana (si la pantalla es mas
  chica, la ventana se achica entera, y las coordenadas del mouse siguen
  siendo las del programa).
- Colores con nombre: rojo, verde, azul, amarillo, celeste, magenta,
  naranja, rosa, gris, blanco, negro. Otros: `pincel_rgb(r, g, b)`.
- La letra es monoespaciada: cada caracter mide 0.6 x el tamano. El
  texto ancla su esquina superior izquierda. `ancho_texto(c)` da el ancho.
- `y` y `o` son palabras reservadas: no se pueden usar como nombres.

## Ventana y dibujo (G1)

| Funcion | Que hace |
| --- | --- |
| `abrir_ventana(ancho, alto, "titulo")` | abre la ventana (50 a 2000) |
| `cerrar_ventana()` | la cierra |
| `ventana_abierta()` | falso cuando el usuario la cerro |
| `fondo_ventana("color")` | color de fondo |
| `pincel_color("c")`, `pincel_rgb(r,g,b)` | color con que se dibuja |
| `pincel_grosor(n)`, `pincel_texto(tamano)` | grosor de linea, tamano de letra |
| `limpiar_ventana()` | borra el cuadro que se esta armando |
| `dibujar_linea(x1,y1,x2,y2)` | linea |
| `dibujar_rectangulo(x,y,ancho,alto)` / `rellenar_rectangulo(...)` | contorno / relleno |
| `dibujar_circulo(x,y,radio)` / `rellenar_circulo(...)` | centro y radio |
| `rellenar_triangulo(x1,y1,x2,y2,x3,y3)` | triangulo |
| `dibujar_texto(x,y,"texto")`, `ancho_texto("texto")` | texto |
| `mostrar_ventana()` | muestra el cuadro armado (y cede ~16 ms) |

Nada se ve hasta `mostrar_ventana()`. Una animacion es un bucle
`mientras (ventana_abierta()) { limpiar_ventana(); ...; mostrar_ventana(); }`.

## Entrada (G2)

Se consulta en cada cuadro (polling).

| Funcion | Que da |
| --- | --- |
| `mouse_x()`, `mouse_y()` | donde esta el puntero |
| `mouse_clic_izquierdo()` | verdadero UNA vez por clic (se gasta al preguntarlo) |
| `mouse_clic_derecho()` | igual, boton derecho (telefono: mantener apretado 400 ms) |
| `ultimo_clic_x()`, `ultimo_clic_y()` | donde fue el ultimo clic consumido |
| `tecla_presionada("izquierda")` | si esa tecla esta apretada ahora: `izquierda`, `derecha`, `arriba`, `abajo`, `espacio`, `enter`, `escape`, `borrar` o una letra/numero |
| `tecla_escrita()` | el texto tipeado desde la ultima consulta |
| `dibujar_boton("id", x, y, ancho, alto, "texto")` | dibuja un boton (resalta al pasar el mouse) |
| `boton_clic("id")` | verdadero una vez por clic izquierdo dentro del boton |

Los botones se dibujan en cada cuadro, como todo. Hasta 32 clics quedan
en cola entre consultas.

## Errores

- `EJE-011`: dibujar sin ventana abierta. `EJE-012`: mas de 20000
  figuras sin mostrar (falta `limpiar_ventana()`). `EJE-013`: tamano de
  ventana fuera de 50..2000. `EJE-014`: rgb fuera de 0..255.
- `SEM-070`: argumento del tipo equivocado. `SEM-071`: color desconocido.

## Ejemplos

Archivo > Ejemplos (o la lista del playground): grafico-formas,
grafico-tablero, grafico-pelota, grafico-mouse y grafico-buscaminas
(el juego completo, con clic izquierdo para descubrir, derecho para
bandera y boton Nueva). Tutoriales 12 a 14 en la app.
