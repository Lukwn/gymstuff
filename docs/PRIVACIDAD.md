# Política de privacidad de gymstuff

Última actualización: 27 de diciembre de 2026.

gymstuff es una app de Android para registrar entrenos. No tiene servidor propio, cuentas, anuncios ni telemetría: quien la
desarrolla no recibe ni puede ver tus datos.

## Datos en el móvil

Entrenos, rutinas, medidas, notas, fotos y ajustes se guardan en tu móvil. Si tienes activada la copia de seguridad de
Android, el sistema puede incluirlos en ella. Los ficheros que exportas o compartes van a donde tú elijas.

## Google Drive (opcional)

Solo si pulsas **Conectar con Google Drive**:

- **Permiso:** la app pide `drive.file`, que solo da acceso a los ficheros que crea ella. No puede ver el resto de tu Drive.
- **Uso:** guarda copias de tus datos y fotos en la carpeta `gymstuff` de tu Drive, las lista, las restaura cuando lo pides
  y mueve a la papelera las antiguas. No se usa para nada más.
- **Correo:** lee la dirección de la cuenta conectada para enseñártela en la app. Se guarda en el móvil.
- **Con quién se comparte:** con nadie. Los datos van directamente de tu móvil a tu Drive.
- **Credenciales:** las gestionan los servicios de Google del móvil; la app no las guarda.

El uso de la información recibida de las API de Google cumple la
[política de datos de usuario de los servicios de API de Google](https://developers.google.com/terms/api-services-user-data-policy),
incluidos los requisitos de uso limitado.

## Health Connect (opcional)

Solo si das permiso en Health Connect (se pide desde **Progreso → Salud**):

- **Qué lee:** tus pasos y tus registros de peso, con la app o el dispositivo del que viene cada dato. Los pasos, los de
  los últimos 7 días y, para un resumen semanal, los de esa semana y las 4 anteriores. Sin el permiso de historial, solo
  datos de los últimos 30 días; con él, todos los pesos.
- **Cuándo:** al abrir **Progreso → Salud** y, mientras tengas dado el permiso, también al abrir Inicio, que enseña los
  pasos de la semana y el último peso, y los pasos al abrir un resumen semanal.
- **Uso:** enseñártelos en esas pantallas y, si guardas los pesos en Medidas, usarlos en tus gráficas, objetivos y
  resumen semanal. La app no escribe nada en Health Connect.
- **Conservación:** los pasos no se guardan nunca. Los pesos solo se guardan en tu móvil si enciendes **Guardar en
  Medidas** (viene apagado); entonces quedan con el resto de tus medidas. Apagarlo no borra los guardados. Lo que enseña
  Inicio se queda solo en memoria hasta que la app se cierra; el resto se vuelve a leer al abrir la pantalla.
- **Con quién se comparte:** con nadie. Los pasos no salen de tu móvil. Los pesos guardados van donde vayan tus medidas:
  los ficheros que exportas, las copias de seguridad (también la de Android, si la tienes activada) y las de tu Google
  Drive, si está conectado.

## GitHub

Al abrir **Más → Actualizar gymstuff**, la app consulta y descarga versiones de GitHub, que recibe tu dirección IP como
cualquier web. No se envía ningún dato tuyo de la app.

## Borrar tus datos

- **En el móvil:** desinstala la app o borra sus datos en los ajustes de Android.
- **En Drive:** borra la carpeta `gymstuff`. Desconectar Drive en la app no borra las copias.
- **El permiso:** quítalo en las [conexiones de tu cuenta de Google](https://myaccount.google.com/connections).
- **Health Connect:** quita el permiso en Health Connect, en los permisos de las apps (**Progreso → Salud → Abrir Health Connect**).
  Los pesos que hayas guardado en Medidas siguen ahí hasta que los borres en Medidas; las copias ya hechas los conservan.

## Contacto

Abre una incidencia en [GitHub](https://github.com/Lukwn/gymstuff/issues). Es pública: no incluyas datos personales.
