# Sistema POS de Almacén v1.0.0 — Rama `fase-1-Refactorizacion-Comercial`

> **Base comercial v1.0.0** del Sistema POS de Almacén en **Java 21 + Swing**.
> Esta rama consolida la versión lista para entrega inicial luego de la refactorización comercial de **Fase 1** (versión unificada `1.0.0`, desacoplamiento de branding, plantilla `.env.example` versionada y limpieza de configuración).

---

## ¿Qué incluye esta rama?

### Cambios específicos de `fase-1-Refactorizacion-Comercial`
- **Versión unificada `1.0.0`** en `pom.xml`, lanzador de Windows (`ejecutar_windows.bat`) y pie de pantalla principal.
- **Branding desacoplado del código:** el nombre del comercio (`NEGOCIO_NOMBRE`) y el contacto de soporte (`SOPORTE_CONTACTO`) se leen desde `.env` mediante `ConfiguracionEnv`.
- **Plantilla `.env.example` versionada** con todas las variables documentadas y reglas de `.gitignore` actualizadas para proteger credenciales y datos locales.
- **Documentación inicial** para instalación, configuración, ejecución y testing.

### Funcionalidades base del sistema en esta rama
- **Punto de Venta (POS):** escaneo rápido por código de barras, atajos de teclado (`F2` catálogo, `F4` tickets del día, `F8` cobro QR, `F12` cobrar), edición/eliminación de renglones y cálculos exactos con `BigDecimal`.
- **Productos pesables (`$/Kg`):** cálculo automático de kilos y gramos a partir del monto en pesos ingresado en mostrador, con descuento exacto de stock decimal.
- **Cobro con QR Mercado Pago (Instore Orders):** comunicación HTTPS/TLS 1.2+ con `java.net.http.HttpClient`, polling asíncrono en `SwingWorker` sin bloquear la interfaz y modo simulación local (`MP_MODO_SIMULACION=true`).
- **Cuentas Corrientes (Fiado):** alta, edición y baja segura de clientes deudores, historial completo de tickets y registro transaccional de pagos parciales o totales con **imputación FIFO**.
- **Gestión de productos y stock:** búsqueda en catálogo, modalidad pesable explícita, actualización masiva de precios (por porcentaje en categoría o monto fijo en lote), carga manual e importación transaccional desde `.xlsx` / `.csv` (con protección contra XXE y Zip Bombs).
- **Métricas de negocio:** recaudación diaria, semanal y mensual, saldo total pendiente de fiado, ranking de productos más y menos vendidos por período y desglose por día de la semana.
- **Persistencia confiable:** SQLite local en modo `WAL` (`foreign_keys = ON`, `synchronous = FULL`), transacciones ACID y backups diarios atómicos (`VACUUM INTO`) rotados automáticamente en `datos_almacen/backups/`.

### Alcance de esta rama
Esta rama corresponde **exclusivamente a la Fase 1 (base comercial v1.0.0)**. No incluye cambios de fases posteriores:
- **Fase 2** (en ramas posteriores): roles (`ADMIN`/`ENCARGADO`/`CAJERO`), apertura/arqueo/cierre de caja, pagos mixtos, anulación de ventas y tema oscuro.
- **Fase 3** (en ramas posteriores): costo/margen/ganancia real, exportación CSV/Excel, fiados avanzados y proveedores.

---

## Requisitos

- **JDK 21** (Java 21 LTS).
- **Apache Maven 3.8+** (opcional si se compila directamente con `javac` y las librerías de `lib/`).
- Cuenta de **Mercado Pago Developers** con QR fijo configurado *(solo para cobros QR reales en producción)*.

---

## Configuración inicial

1. Copiar la plantilla `.env.example` en la raíz del proyecto como `.env`:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Completar las variables en `.env`:

| Variable | Uso | Valor por defecto en `.env.example` |
| --- | --- | --- |
| `ACCESS_TOKEN` | Bearer Token de Mercado Pago | *(vacío)* |
| `USER_ID` | Collector ID del vendedor en MP | *(vacío)* |
| `EXTERNAL_POS_ID` | Identificador externo de la caja/QR | `CAJA01` |
| `MP_POLLING_INTERVAL_MS` | Intervalo de polling QR (ms) | `3000` |
| `MP_POLLING_TIMEOUT_SECONDS` | Timeout de espera QR (s) | `180` |
| `MP_MODO_SIMULACION` | Simular cobro QR sin API real | `false` |
| `DB_ENGINE` | Motor de BD (`SQLITE` o `MYSQL`) | `SQLITE` |
| `NEGOCIO_NOMBRE` | Nombre visible del comercio | `Mi Almacén` |
| `SOPORTE_CONTACTO` | Texto de soporte en el pie de UI | `Sistema POS de Almacén v1.0` |

> **Importante:** nunca versionar `.env` con credenciales reales ni la carpeta `datos_almacen/`.

---

## Compilación y ejecución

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
│   ├── conexion/               # ConexionBD (SQLite WAL, DDL, backups)
│   ├── controlador/            # ControladorAlmacen (lógica de negocio)
│   ├── dao/                    # Acceso a datos SQL (Producto, Venta, ClienteDeudor, Metrica)
│   ├── modelo/                 # Entidades de dominio con BigDecimal
│   ├── servicio/               # MercadoPagoService (API REST QR Instore)
│   ├── util/                   # ConfiguracionEnv, MonedaUtil, LectorPlanillaExcel
│   └── vista/                  # Interfaz Swing (CardLayout + diálogos modales)
├── src/main/resources/
│   ├── logback.xml             # Logs rotativos diarios en logs/
│   └── sql/esquema_almacen.sql # Referencia del modelo relacional
├── src/test/java/              # Pruebas unitarias y de integración (JUnit 5)
├── .env.example                # Plantilla de variables de entorno
├── ejecutar_windows.bat        # Lanzador rápido en Windows
└── pom.xml                     # Configuración Maven (Java 21)
```
