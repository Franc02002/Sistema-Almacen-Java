# Sistema POS de Almacén v1.0

Aplicación de escritorio en **Java 21 + Swing** para la gestión integral de almacenes, despensas y comercios minoristas. Incluye punto de venta con lector de código de barras, productos pesables calculados por monto en pesos, cobro con **QR Atendido de Mercado Pago**, cuentas corrientes ("fiado") con imputación FIFO, carga masiva de stock desde planillas Excel/CSV y panel de métricas de negocio.

## Funcionalidades principales

- **Punto de Venta (POS):** escaneo rápido por código de barras, atajos de teclado (`F2` catálogo, `F4` tickets del día, `F8` cobro QR, `F12` cobrar), modificación y eliminación de renglones, cálculo preciso en `BigDecimal`.
- **Productos pesables (`$/Kg`):** cálculo automático de peso en kilos y gramos a partir del monto en pesos ingresado en mostrador, con control exacto de stock decimal.
- **Cobro con QR Mercado Pago (Instore Orders):** comunicación HTTPS/TLS 1.2+ con `java.net.http.HttpClient`, polling asíncrono en `SwingWorker` sin bloquear la interfaz y modo simulación configurable para pruebas locales.
- **Cuentas Corrientes (Fiado):** alta/edición/baja segura de clientes deudores, historial completo de tickets y registro transaccional de pagos parciales o totales con imputación FIFO.
- **Gestión de productos y stock:** catálogo con búsqueda, modalidad pesable explícita, actualización masiva de precios (por porcentaje en categoría o monto fijo en lote), ingreso manual e importación transaccional desde `.xlsx` / `.csv` (con protección contra XXE y Zip Bombs).
- **Métricas de negocio:** recaudación diaria, semanal y mensual, saldo total pendiente de fiado, ranking de productos más y menos vendidos por período y desglose por día de la semana.
- **Persistencia confiable:** SQLite local en modo `WAL` con `foreign_keys = ON`, `synchronous = FULL`, transacciones ACID y backups diarios atómicos (`VACUUM INTO`) rotados automáticamente en `datos_almacen/backups/`.

## Requisitos

- **JDK 21** (Java 21 LTS).
- **Apache Maven 3.8+** (opcional si se compila directamente con `javac` y las librerías en `lib/`).
- Cuenta de **Mercado Pago Developers** con QR fijo configurado (solo si se utiliza cobro QR real en producción).

## Configuración inicial

1. Copiar la plantilla `.env.example` en la raíz del proyecto con el nombre `.env`:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Completar las variables necesarias en `.env`:
   - **Mercado Pago:** `ACCESS_TOKEN`, `USER_ID`, `EXTERNAL_POS_ID` (o `MP_MODO_SIMULACION=true` para probar sin credenciales).
   - **Base de datos:** `DB_ENGINE=SQLITE` por defecto (crea automáticamente `datos_almacen/almacen_local.db`).
   - **Identidad del comercio:** `NEGOCIO_NOMBRE` y `SOPORTE_CONTACTO` (opcionales).

> **Importante:** Nunca versionar el archivo `.env` con credenciales reales ni la carpeta `datos_almacen/`.

## Compilación y ejecución

### Con Maven

```powershell
mvn clean compile
mvn exec:java
```

### Con JDK 21 (sin Maven en el PATH)

```powershell
# Compilar fuentes principales y copiar recursos
$sources = Get-ChildItem -Path src\main\java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac -encoding UTF-8 -cp "lib\*" -d target\classes $sources
Copy-Item src\main\resources\* target\classes\ -Recurse -Force

# Ejecutar en Windows
.\ejecutar_windows.bat
```

## Pruebas automatizadas

Con Maven:

```powershell
mvn test
```

Con JUnit Console Standalone (si está presente en `target\test-tools\`):

```powershell
$libs = (Get-ChildItem "lib\*.jar" | ForEach-Object { $_.FullName }) -join ";"
java -jar target\test-tools\junit-platform-console-standalone-1.10.2.jar execute `
  -cp target\classes -cp target\test-classes -cp "$libs" `
  --scan-class-path target\test-classes
```

Las pruebas de integración utilizan directorios temporales aislados y no modifican `datos_almacen/almacen_local.db`.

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
