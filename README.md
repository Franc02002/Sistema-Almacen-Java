# Sistema POS de Almacén v1.0.0 — Rama `feat/fase-2-comercial`

> **Fase 2 Comercial** del Sistema POS de Almacén en **Java 21 + Swing + FlatLaf**.
> Extiende la base comercial de Fase 1 sumando control de usuarios y roles, apertura/arqueo/cierre de caja, pagos mixtos, cobro en efectivo con vuelto, anulación de ventas, promociones por categoría, impresión de tickets, configuración desde la interfaz, tema oscuro y empaquetado para Windows.

---

## Novedades incorporadas en `feat/fase-2-comercial`

### Seguridad, usuarios y roles
- **Login y gestión de usuarios:** `DialogoLogin`, `VentanaGestionUsuarios`, `UsuarioDAO` y hash de contraseñas con `PasswordUtil`.
- **Roles de acceso:** `ADMIN`, `ENCARGADO` y `CAJERO` con permisos diferenciados sobre acciones sensibles.

### Caja, turnos y arqueo
- **Gestión de turnos de caja:** apertura, movimientos manuales (ingresos/egresos), arqueo y cierre desde `VentanaCajaArqueo` (`CajaTurnoDAO`, `CajaTurno`, `MovimientoCaja`, `ResumenArqueoCaja`).
- **Caso caja sin efectivo inicial:** lógica específica para operar cuando el turno arranca con `$0` en efectivo (commit `4863c62`), avisando y controlando vuelto/disponibilidad en `DialogoCobroEfectivo`, `VentanaCajaArqueo` y `VentanaNuevaVenta`.

### Ventas, cobros y promociones
- **Cobro en efectivo con vuelto:** `DialogoCobroEfectivo` con cálculo automático de vuelto y validación de efectivo en caja.
- **Pagos mixtos:** combinación de múltiples medios de pago en una misma venta (`DialogoPagoMixto`, `PagoVenta`).
- **Anulación de ventas:** reversión transaccional de stock, registros de caja/pagos y saldo asociado.
- **Promociones por categoría:** reglas configurables mediante `PromocionCategoria` y `GestorPromociones`.
- **Impresión de tickets:** servicio dedicado `ImpresionTicketService`.

### Administración, UI y distribución
- **Configuración desde la app:** `VentanaConfiguracion`, `ConfiguracionDAO` y `ConfiguracionNegocio`.
- **Baja segura de productos:** gestión mejorada en `ProductoDAO` y `VentanaGestionProductos`.
- **Tema oscuro e interfaz renovada:** Look and Feel **FlatLaf 3.5.4** (`lib/flatlaf-3.5.4.jar`) integrado en `EstiloUI`.
- **Empaquetado Windows:** script `empaquetar_windows.ps1` para generar el paquete listo para usar en PC.

---

## Funcionalidades base (heredadas de Fase 1)

- **Punto de Venta (POS):** escaneo por código de barras, atajos de teclado (`F2`, `F4`, `F8`, `F12`), edición/eliminación de renglones y cálculos exactos con `BigDecimal`.
- **Productos pesables (`$/Kg`):** cálculo automático de peso a partir del monto en pesos y descuento exacto de stock decimal.
- **Cobro con QR Mercado Pago (Instore Orders):** HTTPS/TLS 1.2+ con `java.net.http.HttpClient`, polling asíncrono en `SwingWorker` y modo simulación (`MP_MODO_SIMULACION=true`).
- **Cuentas Corrientes (Fiado):** alta/edición/baja segura de clientes deudores, historial de tickets e imputación FIFO de pagos parciales o totales.
- **Carga masiva de stock:** ingreso manual e importación transaccional desde `.xlsx` / `.csv` (con protección contra XXE y Zip Bombs).
- **Métricas de negocio:** recaudación diaria, semanal y mensual, saldo de fiado y ranking de productos por período.
- **Persistencia confiable:** SQLite local en modo `WAL` (`foreign_keys = ON`, `synchronous = FULL`), transacciones ACID y backups diarios atómicos (`VACUUM INTO`) en `datos_almacen/backups/`.

### Alcance de esta rama
Esta rama corresponde a la **Fase 2 Comercial**. No incluye todavía los módulos de **Fase 3** (costo/margen/ganancia real, exportación CSV/Excel de reportes, fiados pro con tope de crédito/WhatsApp ni gestión de proveedores).

---

## Requisitos

- **JDK 21** (Java 21 LTS).
- **Apache Maven 3.8+** (opcional si se compila con `javac` y `lib/`).
- Cuenta de **Mercado Pago Developers** con QR fijo *(solo para cobros QR reales en producción)*.

---

## Configuración inicial

1. Copiar `.env.example` en la raíz del proyecto como `.env`:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Completar las variables necesarias en `.env`:
   - **Mercado Pago:** `ACCESS_TOKEN`, `USER_ID`, `EXTERNAL_POS_ID`, `MP_POLLING_INTERVAL_MS`, `MP_POLLING_TIMEOUT_SECONDS`, `MP_MODO_SIMULACION`.
   - **Base de datos:** `DB_ENGINE=SQLITE` por defecto (crea `datos_almacen/almacen_local.db`).
   - **Identidad del comercio:** `NEGOCIO_NOMBRE` y `SOPORTE_CONTACTO` *(también configurables desde la pantalla de Configuración en esta fase)*.

> **Importante:** nunca versionar `.env` con credenciales reales ni la carpeta `datos_almacen/`.

---

## Compilación, ejecución y empaquetado

### Con Maven
```powershell
mvn clean compile
mvn exec:java
```

### Con JDK 21 (sin Maven en el PATH)
```powershell
$sources = Get-ChildItem -Path src\main\java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac -encoding UTF-8 -cp "lib\*" -d target\classes $sources
Copy-Item src\main\resources\* target\classes\ -Recurse -Force

# Ejecutar en Windows
.\ejecutar_windows.bat
```

### Empaquetar para Windows
```powershell
.\empaquetar_windows.ps1
```

---

## Pruebas automatizadas (JUnit 5)

Con Maven:
```powershell
mvn test
```

Con JUnit Console Standalone (si está en `target\test-tools\`):
```powershell
$libs = (Get-ChildItem "lib\*.jar" | ForEach-Object { $_.FullName }) -join ";"
java -jar target\test-tools\junit-platform-console-standalone-1.10.2.jar execute `
  -cp target\classes -cp target\test-classes -cp "$libs" `
  --scan-class-path target\test-classes
```

Suite incluida en esta rama (directorios temporales aislados, no modifica `datos_almacen/almacen_local.db`):
- `Fase2ComercialIntegracionTest`
- `CuentasCorrientesIntegracionTest`
- `MejorasNegocioPosTest`
- `MetricaDAOIntegracionTest`
- `Oleada3DeudaTecnicaTest`
- `VentasPesablesIntegracionTest`
- `DetalleVentaTest`
- `MercadoPagoServiceTest`

---

## Estructura del proyecto

```text
SistemaAlmacenJava/
├── src/main/java/almacen/
│   ├── Principal.java          # Punto de entrada
│   ├── conexion/               # ConexionBD (SQLite WAL, DDL, migraciones, backups)
│   ├── controlador/            # ControladorAlmacen (lógica de negocio y coordinación)
│   ├── dao/                    # CajaTurno, ClienteDeudor, Configuracion, Metrica, Producto, Usuario, Venta
│   ├── modelo/                 # Entidades de dominio con BigDecimal
│   ├── servicio/               # MercadoPagoService, ImpresionTicketService
│   ├── util/                   # ConfiguracionEnv, GestorPromociones, LectorPlanillaExcel, MonedaUtil, PasswordUtil
│   └── vista/                  # Interfaz Swing + FlatLaf (ventanas y diálogos modales)
├── src/main/resources/
│   ├── logback.xml             # Logs rotativos diarios en logs/
│   └── sql/esquema_almacen.sql # Referencia del modelo relacional
├── src/test/java/              # Pruebas unitarias y de integración (JUnit 5)
├── lib/                        # Dependencias JAR (incluye flatlaf-3.5.4.jar)
├── .env.example                # Plantilla de variables de entorno
├── ejecutar_windows.bat        # Lanzador rápido en Windows
├── empaquetar_windows.ps1      # Script de empaquetado para Windows
└── pom.xml                     # Configuración Maven (Java 21)
```
