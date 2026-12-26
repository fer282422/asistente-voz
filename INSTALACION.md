# Instalar y probar la app en Windows

## 1. Ejecutar el instalador

Haz doble clic en **INSTALAR.cmd**, en esta carpeta. No pide permisos de administrador.

- Instala el JDK 17 y el SDK de Android en tu carpeta de usuario (`%LOCALAPPDATA%`).
- Compila la app.
- Si el celular está conectado, instala la app en él.

Si Windows muestra "Windows protegió su PC", pulsa **Más información** y **Ejecutar de todas formas**.

Instalar el SDK implica aceptar su licencia: https://developer.android.com/studio/terms

Si algo falla, manda una captura. Puedes ejecutar el instalador las veces que quieras: solo descarga lo que falte.

## 2. Preparar el celular (Android 12 o superior para usar la voz)

1. Ajustes > Acerca del teléfono > toca 7 veces **Número de compilación**.
2. En Opciones de desarrollador, activa **Depuración por USB**.
3. Conecta el cable y acepta el aviso que sale en el celular.
4. **Solo en Xiaomi, Redmi y POCO:** en Ajustes > Ajustes adicionales > Opciones de desarrollador, activa también **Instalar vía USB**. Puede pedir tu cuenta Xiaomi y una SIM.
5. Deja el celular desbloqueado y haz doble clic otra vez en **INSTALAR.cmd**.
6. Si sale un aviso en el celular, pulsa **Instalar** enseguida: se cancela solo en unos segundos.

En el celular aparece la app **Aura María**.

## Sin cable

Pasa este archivo al celular, ábrelo allí y acepta instalar apps de origen desconocido: `app\build\outputs\apk\debug\app-debug.apk`

## Permisos dentro de la app

Abre **Aura María**. Cada permiso es un interruptor que muestra si está puesto. Al tocarlo se abre la pantalla de Android para confirmarlo, y al volver se ve cómo quedó.

1. **Escuchar mientras uso otras apps:** enciende la escucha y pide el micrófono. Debajo se lee lo último que oyó o por qué no está escuchando.
2. **Usar el micrófono:** hace falta para todo.
3. **Adelantar y retroceder:** activa "Aura María" en la lista. Android lo llama "acceso a notificaciones", pero la app no lee ninguna.
4. **Omitir anuncios, Shorts y ver el indicador:** entra en "Apps descargadas" (o "Servicios instalados") y activa "Aura María". Con esto los anuncios se omiten solos; se apaga con el interruptor **Omitir anuncios sin decir nada**.
5. **Cambiar el brillo:** solo hace falta para las órdenes de brillo.
6. **Evitar que el celular cierre la app:** acepta el aviso. En Xiaomi, activa además **Inicio automático** en Ajustes > Apps > Aura María.
7. **Mostrar avisos:** para ver el aviso fijo con el botón Detener.
8. **Instalar las versiones nuevas de Aura María:** para actualizar sin cable.
9. **Botón en el panel superior:** para encender y apagar la escucha desde arriba.

Si Android dice "Configuración restringida" en el paso 3 o el 4, abre Ajustes > Apps > Aura María, toca los tres puntos de arriba y elige **Permitir configuración restringida**.

## Encender y apagar por voz

- **Encender:** la escucha se enciende al abrir Aura María. Por voz, di "Ok Google, abre Aura María": apagada, la app no puede oírte, así que la abre el asistente de Google.
- **Apagar:** di "apaga Aura María" o "apaga el asistente".

## Actualizar sin cable

1. En el PC, haz doble clic en **PUBLICAR.cmd**. Sube el código a GitHub y publica la versión, preguntando antes de cada paso.
2. La primera vez, abre después **INSTALAR.cmd** con el celular conectado, para que la app sepa dónde buscar.
3. Desde entonces la app avisa cuando hay una versión nueva. Ábrela, toca **Hay una versión nueva: descargar** y, al terminar, **Instalar la versión nueva**. Confirma en la pantalla de Android.

Si el botón de la app falla, abre en el navegador del celular la página de tu repositorio en GitHub, entra en **Releases** y descarga `asistente-voz.apk`.
