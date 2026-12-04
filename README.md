# Sistema de Matrículas SOA - I.E.P. Señor de los Milagros

Backend modular basado en Arquitectura Orientada a Servicios (SOA) desarrollado en Java 17 y Spring Boot 3.3.5 para la gestión de matrículas, control financiero y autenticación por roles.

---

## Requisitos previos

- **JDK 17** instalado (configurar `JAVA_HOME` apuntando al JDK 17).
- **XAMPP** (MySQL / MariaDB corriendo en el puerto `3306`, usuario `root` sin contraseña).
- **RabbitMQ** (opcional en local, puerto `5672`; si no está activo, el registro de matrícula continúa y deja la advertencia en consola).
- **SMTP** (opcional; necesario para que el apoderado reciba el correo de confirmación de pago).

---

## Servicios incluidos y puertos

| Servicio | Carpeta | Puerto | Base de datos |
| :--- | :--- | :---: | :--- |
| `auth-service` | `/auth-service` | `8085` | `colegio_auth_db` |
| `tesoreria-service` | `/tesoreria-service` | `8081` | `colegio_tesoreria_db` |
| `alumnos-service` | `/alumnos-service` | `8082` | `colegio_estudiante_db` |
| `matricula-service` | `/` (raíz) | `8080` | `colegio_matricula_db` |
| `reporte-service` | `/reporte-service` | `8084` | *(sin BD propia)* |

---

## 1. Preparar la base de datos (XAMPP)

1. Abrir el panel de control de **XAMPP** e iniciar **Apache** y **MySQL**.
2. Entrar a `http://localhost/phpmyadmin`.
3. Ir a la pestaña **Importar** (o **SQL**) y ejecutar el archivo:
   ```text
   sql/init_soa_xampp.sql
   ```
   Esto crea las 5 bases de datos del esquema (`colegio_auth_db`, `colegio_estudiante_db`, `colegio_tesoreria_db`, `colegio_matricula_db`, `colegio_academico_db`) junto con los usuarios, alumnos, deudas y aulas de prueba.

---

## 2. Cómo levantar los servicios

Se recomienda abrir **5 terminales** (PowerShell o CMD) en la raíz del proyecto y ejecutar los servicios en este orden:

### Terminal 1 — `auth-service` (Puerto 8085)
Encargado del login y emisión de tokens JWT.
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
.\mvnw.cmd -f auth-service\pom.xml spring-boot:run
```

### Terminal 2 — `tesoreria-service` (Puerto 8081)
Encargado de validar deudas vencidas (RN-01), generar cargos y ejecutar compensación Saga.
```cmd
set "JAVA_HOME=C:\Program Files\Java\jdk-17"
set "APP_PAYMENTS_DEMO_PUBLIC_URL="
mvnw.cmd -f tesoreria-service\pom.xml spring-boot:run
```
Tesorería detecta automáticamente la IPv4 de Wi-Fi o Ethernet para que la cámara del teléfono abra el enlace sin que ingreses la IP. El teléfono y la PC deben estar en la misma Wi-Fi y el puerto `8081` debe estar permitido en el firewall. Usa **Escanear con cámara** dentro del portal para probar desde la misma PC sin depender del teléfono. Si el teléfono está fuera de la red local, hace falta alojar el servicio en una URL pública. El enlace vence en 5 minutos.

### Terminal 3 — `alumnos-service` (Puerto 8082)
Gestión de estudiantes reales y apoderados en `colegio_estudiante_db`.
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
.\mvnw.cmd -f alumnos-service\pom.xml spring-boot:run
```

### Terminal 4 — `matricula-service` (Puerto 8080)
Orquestador principal (`ProcesoMatricula`) y frontend web integrado.
Para enviar confirmaciones al correo del apoderado al acreditarse un pago, configura SMTP en esta terminal. No guardes estas credenciales en archivos del repositorio:
```cmd
set JAVA_HOME=C:\Program Files\Java\jdk-17
set APP_NOTIFICATION_EMAIL_ENABLED=true
set APP_NOTIFICATION_EMAIL_FROM=tu-correo@gmail.com
set MAIL_HOST=smtp.gmail.com
set MAIL_PORT=587
set MAIL_USERNAME=tu-correo@gmail.com
set MAIL_PASSWORD=TU_CONTRASENA_DE_APLICACION
mvnw.cmd spring-boot:run
```

Reemplaza los valores de Gmail por tu cuenta y una contraseña de aplicación vigente. Ejecuta los comandos en la misma ventana CMD; reinicia el servicio después de cambiar variables. El correo se envía al email guardado en el registro del apoderado (no necesariamente al remitente `MAIL_USERNAME`) cuando una matrícula cambia de `PENDIENTE_PAGO` a `REGISTRADA`. Para corregir un contacto existente, en Gestión de estudiantes selecciona su apoderado y usa el campo **Guardar correo**. Los pagos que ya estaban confirmados no reenvían la notificación; prueba con un nuevo cargo pendiente.

El año lectivo predeterminado es 2027. Al confirmarse la matrícula se crean automáticamente 10 cargos de pensión de S/. 400, con vencimientos mensuales del 22 de marzo al 22 de diciembre de 2027. El cargo de matrícula de S/. 300 permanece separado. Los valores se pueden ajustar con `APP_ACADEMIC_YEAR`, `APP_PENSION_INSTALLMENTS`, `APP_PENSION_MONTHLY_AMOUNT` y `APP_PENSION_FIRST_DUE_DATE`; si cambias el año lectivo, define `APP_ACADEMIC_YEAR` con el mismo valor en las terminales de Tesorería y Matrícula. Reinicia ambos servicios después de cambiarlo.

### Terminal 5 — `reporte-service` (Puerto 8084)
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
.\mvnw.cmd -f reporte-service\pom.xml spring-boot:run
```

Tesorería habilita por defecto el endpoint de pago demo local (`APP_PAYMENTS_DEMO_ENABLED=true`). Solo marca el cargo como pagado en la base de datos; no conecta con bancos, Yape ni Plin. Desactívalo fuera de demostraciones.

> **Nota:** Si PowerShell ya tiene `JAVA_HOME` configurado en las variables del sistema, no hace falta escribir la primera línea.

---

## 3. Accesos al sistema

Una vez levantados los servicios:

- **Sistema Web (Frontend):** `http://localhost:8080`
- **Swagger Matrícula:** `http://localhost:8080/swagger-ui.html`
- **Swagger Tesorería:** `http://localhost:8081/swagger-ui.html`
- **Swagger Alumnos:** `http://localhost:8082/swagger-ui.html`
- **Swagger Reportes:** `http://localhost:8084/swagger-ui.html`
- **Swagger Auth:** `http://localhost:8085/swagger-ui.html`

---

## 4. Datos de prueba en el módulo de Matrícula

No se incluyen aquí nombres de usuario ni contraseñas. Gestiona las credenciales fuera de esta guía.

- **Vacantes de secundaria:** 1ro (30), 2do (28), 3ro (25), 4to (7; 33 de 40 ocupadas) y 5to (1; para validar concurrencia/cola).
- **Matrícula exitosa (HTTP 201):** Estudiante `550e8400-e29b-41d4-a716-446655440001` o `...0002` (sin deuda) + aula `550e8400-e29b-41d4-a716-446655440011` (1ro de secundaria).
- **Rechazo por deuda vencida RN-01 (HTTP 422):** Estudiante `550e8400-e29b-41d4-a716-446655440003` (Andrea Silva).
- **Cola de espera:** registra un estudiante en aula `550e8400-e29b-41d4-a716-446655440015` (5to); tras consumir su última vacante, la siguiente solicitud puede entrar a la cola.
- **Rechazo por matrícula duplicada (HTTP 409):** Intentar registrar al mismo estudiante más de una vez en el año lectivo, aunque seleccione otra aula.

El portal del estudiante muestra cargos pendientes, vencidos, pagados y cancelados junto con las deudas. Tesorería genera un QR escaneable localmente (sin depender de un CDN); el botón de simulación marca el cargo como pagado en la base de datos, sin transferencia real. El pago de una cuota de pensión no intenta confirmar una segunda matrícula.

En Tesorería, selecciona un estudiante para consultar solo sus cargos y deudas, o elige **Todos los estudiantes** para ver el listado completo. Al eliminar un estudiante desde Gestión de estudiantes también se eliminan sus matrículas, cargos, deudas y acceso al portal; **Limpiar huérfanos** permite retirar registros asociados a estudiantes que ya no existen.
