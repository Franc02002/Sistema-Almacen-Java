package almacen.integracion;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.modelo.CajaTurno;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.ConfiguracionNegocio;
import almacen.modelo.DetalleVenta;
import almacen.modelo.MovimientoCaja;
import almacen.modelo.PagoDeuda;
import almacen.modelo.PagoVenta;
import almacen.modelo.Producto;
import almacen.modelo.PromocionCategoria;
import almacen.modelo.ResumenArqueoCaja;
import almacen.modelo.Usuario;
import almacen.modelo.Venta;
import almacen.util.ConfiguracionEnv;
import almacen.util.GestorPromociones;
import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Suite de integración de la Fase 2 (MVP comercializable):
 * 1) Usuarios con hashing PBKDF2, login, roles ADMIN/CAJERO y protección del último ADMIN.
 * 2) Configuración del negocio persistida, promociones configurables y réplica de backup externo.
 * 3) Cobro en efectivo con vuelto, pagos mixtos (PAGO_VENTA) y anulación de tickets con devolución de stock.
 * 4) Ciclo completo de Caja / Arqueo (apertura, ventas, cobros de fiados, ingresos/retiros y cierre).
 * 5) Formateo de comprobantes térmicos 58mm/80mm.
 */
class Fase2ComercialIntegracionTest {

    @TempDir
    Path carpetaTemporal;

    private ControladorAlmacen controlador;

    @BeforeEach
    void setUp() {
        ConexionBD.configurarRutaBackupExterno("");
        ConfiguracionEnv.limpiarOverridesUi();
        GestorPromociones.restablecerPorDefecto();
        ConexionBD.configurarCarpetaDatos(carpetaTemporal.resolve("bd").toString());
        ConexionBD.inicializarBaseDeDatos();
        controlador = new ControladorAlmacen();
    }

    @AfterEach
    void tearDown() {
        ConexionBD.cerrarConexion();
        ConexionBD.configurarRutaBackupExterno("");
        ConfiguracionEnv.limpiarOverridesUi();
        GestorPromociones.restablecerPorDefecto();
    }

    @Test
    @DisplayName("Usuarios PBKDF2: autentica admin inicial, crea cajero y protege al último administrador")
    void usuariosRolesYProteccionUltimoAdmin() {
        // Admin inicial sembrado automáticamente
        assertNull(controlador.iniciarSesion("admin", "clave-mal".toCharArray()));
        Usuario admin = controlador.iniciarSesion("admin", "admin123".toCharArray());
        assertNotNull(admin);
        assertTrue(admin.esAdmin());
        assertTrue(admin.isDebeCambiarClave());

        // Cambiar contraseña borra la bandera inicial
        assertTrue(controlador.cambiarPasswordUsuario(admin.getIdUsuario(), "nueva2026".toCharArray()).startsWith("OK:"));
        assertNull(controlador.iniciarSesion("admin", "admin123".toCharArray()));
        Usuario adminNuevo = controlador.iniciarSesion("admin", "nueva2026".toCharArray());
        assertNotNull(adminNuevo);
        assertFalse(adminNuevo.isDebeCambiarClave());

        // No debe permitir desactivar ni degradar al único ADMIN
        assertTrue(controlador.actualizarUsuario(admin.getIdUsuario(), "Admin", Usuario.ROL_CAJERO, true).startsWith("ERROR:"));
        assertTrue(controlador.actualizarUsuario(admin.getIdUsuario(), "Admin", Usuario.ROL_ADMIN, false).startsWith("ERROR:"));

        // Alta de CAJERO y verificación de rol
        assertTrue(controlador.crearUsuario("caja1", "Lucia Cajera", Usuario.ROL_CAJERO, "1234".toCharArray()).startsWith("OK:"));
        Usuario cajero = controlador.iniciarSesion("caja1", "1234".toCharArray());
        assertNotNull(cajero);
        assertFalse(cajero.esAdmin());
        assertFalse(controlador.esAdminActual());

        // Verificación de credenciales ADMIN sin cambiar la sesión del cajero
        assertNotNull(controlador.verificarCredencialesAdmin("admin", "nueva2026".toCharArray()));
        assertNull(controlador.verificarCredencialesAdmin("caja1", "1234".toCharArray()));
    }

    @Test
    @DisplayName("Configuración del comercio, promociones dinámicas y réplica de backup externo")
    void configuracionPromocionesYBackupExterno() {
        Path carpetaBackupExt = carpetaTemporal.resolve("backup_drive");

        ConfiguracionNegocio cfg = controlador.getConfiguracionNegocio();
        cfg.setNombreNegocio("Almacén Don Pedro");
        cfg.setDireccion("Av. Roca 1234");
        cfg.setTelefono("2984-112233");
        cfg.setCuit("20-30111222-9");
        cfg.setAnchoTicketMm(58);
        cfg.setPromosActivas(false);
        cfg.setRutaBackupExterno(carpetaBackupExt.toString());

        assertTrue(controlador.guardarConfiguracionNegocio(cfg).startsWith("OK:"));

        // Con promos desactivadas, 4 unidades de Higiene NO aplican 8%
        DetalleVenta sinPromo = new DetalleVenta("779001", "Jabon", "Higiene", 4, 1000.00);
        assertFalse(sinPromo.tieneDescuentoAplicado());
        assertEquals(4000.00, sinPromo.getSubtotal(), 0.001);

        // Activar promos y agregar una regla nueva: Bebidas >= 2 -> 10%
        cfg.setPromosActivas(true);
        assertTrue(controlador.guardarConfiguracionNegocio(cfg).startsWith("OK:"));
        assertTrue(controlador.guardarPromocion(
                new PromocionCategoria(0, "Gaseosas", 2, new BigDecimal("10.00"), true)).startsWith("OK:"));

        DetalleVenta conPromoNueva = new DetalleVenta("779002", "Gaseosa 2L", "Gaseosas", 2, 2000.00);
        assertTrue(conPromoNueva.tieneDescuentoAplicado());
        assertEquals(3600.00, conPromoNueva.getSubtotal(), 0.001);

        // Ejecutar backup ahora debe crear el archivo local y replicarlo en carpetaBackupExt
        File backupLocal = controlador.ejecutarBackupAhora();
        assertNotNull(backupLocal);
        assertTrue(backupLocal.exists());
        File replicaExterna = carpetaBackupExt.resolve(backupLocal.getName()).toFile();
        assertTrue(replicaExterna.exists(), "Debe existir la copia de seguridad en la carpeta externa configurada");
    }

    @Test
    @DisplayName("Cobro con vuelto, pago mixto (Efectivo + QR + Fiado), arqueo de caja y anulación con devolución de stock")
    void flujoCompletoCajaVueltoMixtoYAnulacion() {
        controlador.iniciarSesion("admin", "admin123".toCharArray());

        // Productos y cliente fiado
        assertTrue(controlador.guardarProducto("7791001", "Yerba 1Kg", "Almacén", 3000.00, 10.0, 2.0, false).startsWith("OK:"));
        assertTrue(controlador.guardarProducto("2001002", "Queso Cremoso", "Fiambres", 8000.00, 5.000, 1.000, true).startsWith("OK:"));
        assertTrue(controlador.registrarNuevoClienteDeudor("Carlos Perez", "30111222", "2984000000", "Mitre 100").startsWith("OK:"));
        ClienteDeudor carlos = controlador.obtenerClientesConDeuda().get(0);

        // 1. Abrir turno de caja con $10.000 iniciales (antes debe devolver null el efectivo estimado)
        assertNull(controlador.obtenerEfectivoEsperadoEnCajaAbierta());
        assertTrue(controlador.abrirTurnoCaja(10000.00).startsWith("OK:"));
        CajaTurno turno = controlador.obtenerTurnoCajaAbierto();
        assertNotNull(turno);
        assertEquals(0, new BigDecimal("10000.00").compareTo(controlador.obtenerEfectivoEsperadoEnCajaAbierta()));

        // 2. Venta 1 en EFECTIVO por $3000 pagando con $5000 -> vuelto $2000
        controlador.iniciarNuevaVenta();
        assertTrue(controlador.escanearProductoEnVenta("7791001", 1).startsWith("OK:"));
        Venta vEfectivo = controlador.confirmarYFinalizarVenta("EFECTIVO", null, null, new BigDecimal("5000.00"));
        assertNotNull(vEfectivo);
        assertEquals(0, new BigDecimal("5000.00").compareTo(vEfectivo.getMontoRecibidoDecimal()));
        assertEquals(0, new BigDecimal("2000.00").compareTo(vEfectivo.getVueltoDecimal()));
        assertEquals(Integer.valueOf(turno.getIdTurno()), vEfectivo.getIdTurno());

        // 3. Venta 2 en PAGO MIXTO por $5000 ($2000 EFECTIVO + $1500 QR + $1500 FIADO a Carlos)
        controlador.iniciarNuevaVenta();
        assertTrue(controlador.escanearProductoEnVenta("7791001", 1).startsWith("OK:")); // $3000
        assertTrue(controlador.agregarProductoPesablePorMonto("2001002", 2000.00).startsWith("OK:")); // 0.250 Kg
        List<PagoVenta> tramosMixto = Arrays.asList(
                new PagoVenta("EFECTIVO", new BigDecimal("2000.00")),
                new PagoVenta("MERCADO PAGO QR", new BigDecimal("1500.00"), "POS-MIX-1"),
                new PagoVenta("FIADO", new BigDecimal("1500.00"))
        );
        Venta vMixta = controlador.confirmarYFinalizarVenta(
                "MIXTO", Integer.valueOf(carlos.getIdCliente()), tramosMixto, new BigDecimal("2000.00"));
        assertNotNull(vMixta);
        assertEquals("MIXTO", vMixta.getMetodoPago());
        assertEquals(Venta.ESTADO_PENDIENTE_PAGO, vMixta.getEstadoPago());
        assertEquals(0, new BigDecimal("1500.00").compareTo(vMixta.getSaldoPendienteDecimal()));
        assertEquals(3, controlador.buscarVentaPorId(vMixta.getIdVenta()).getPagos().size());

        // 4. Cobro de fiado de $500 en EFECTIVO + $300 por TRANSFERENCIA + movimientos manuales (+$1000 ingreso, -$1500 egreso)
        PagoDeuda reciboFiado = controlador.registrarPagoDeudaCliente(carlos.getIdCliente(), 500.00, "EFECTIVO", "Entrega");
        assertNotNull(reciboFiado);
        PagoDeuda reciboTransf = controlador.registrarPagoDeudaCliente(carlos.getIdCliente(), 300.00, "TRANSFERENCIA", "Transf");
        assertNotNull(reciboTransf);
        assertTrue(controlador.registrarMovimientoCaja(MovimientoCaja.TIPO_INGRESO, 1000.00, "Cambio").startsWith("OK:"));
        assertTrue(controlador.registrarMovimientoCaja(MovimientoCaja.TIPO_EGRESO, 1500.00, "Pago proveedor pan").startsWith("OK:"));

        // Venta 3 por TRANSFERENCIA ($3000) -> suma al conteo de Transf/QR
        controlador.iniciarNuevaVenta();
        assertTrue(controlador.escanearProductoEnVenta("7791001", 1).startsWith("OK:"));
        Venta vTransf = controlador.confirmarYFinalizarVenta("TRANSFERENCIA");
        assertNotNull(vTransf);

        // Arqueo esperado antes de anular:
        // Inicial 10000 + Ventas EFEC (3000 + 2000) + Fiado EFEC (500) + Ingreso (1000) - Egreso (1500) = 15000
        // Transf + QR: 1 tramo QR ($1500) + 1 venta TRANSFERENCIA ($3000) + 1 cobro fiado TRANSFERENCIA ($300) = 3 pagos por $4800
        ResumenArqueoCaja arqueoAntes = controlador.calcularArqueoTurno(turno.getIdTurno());
        assertNotNull(arqueoAntes);
        assertEquals(3, arqueoAntes.getCantidadVentasValidas());
        assertEquals(0, new BigDecimal("15000.00").compareTo(arqueoAntes.getEfectivoEsperadoDecimal()));
        assertEquals(0, new BigDecimal("11000.00").compareTo(arqueoAntes.getTotalVentasValidasDecimal()));
        assertEquals(3, arqueoAntes.getCantidadPagosTransferenciaQr());
        assertEquals(0, new BigDecimal("4800.00").compareTo(arqueoAntes.getMontoPagosTransferenciaQrDecimal()));

        // 5. Anular Venta 1 ($3000 EFECTIVO): debe reintegrar 1 u. de Yerba, bajar recaudación y ajustar arqueo
        Producto yerbaAntesAnular = controlador.buscarProductoPorCodigo("7791001");
        assertEquals(0, new BigDecimal("7.0000").compareTo(yerbaAntesAnular.getStockActualDecimal()));

        assertTrue(controlador.anularTicketVenta(vEfectivo.getIdVenta(), "Error de cobro", "admin").startsWith("OK:"));
        // No se puede anular dos veces
        assertTrue(controlador.anularTicketVenta(vEfectivo.getIdVenta(), "Duplicado", "admin").startsWith("ERROR:"));

        Producto yerbaDespuesAnular = controlador.buscarProductoPorCodigo("7791001");
        assertEquals(0, new BigDecimal("8.0000").compareTo(yerbaDespuesAnular.getStockActualDecimal()));
        assertEquals(8000.00, controlador.obtenerMontoDiarioHoy(), 0.01);

        // Arqueo tras anular venta de $3000 EFEC -> esperado pasa a $12.000; Transf/QR sigue 3 pagos ($4800)
        ResumenArqueoCaja arqueoDespues = controlador.calcularArqueoTurno(turno.getIdTurno());
        assertEquals(2, arqueoDespues.getCantidadVentasValidas());
        assertEquals(1, arqueoDespues.getCantidadVentasAnuladas());
        assertEquals(0, new BigDecimal("12000.00").compareTo(arqueoDespues.getEfectivoEsperadoDecimal()));

        // 6. Cerrar turno con $11.800 contados -> diferencia -$200.00 y verificar historial con columnas Transf/QR
        CajaTurno cerrado = controlador.cerrarTurnoCaja(11800.00, "Faltante cambio chico");
        assertNotNull(cerrado);
        assertFalse(cerrado.estaAbierta());
        assertEquals(0, new BigDecimal("-200.00").compareTo(cerrado.getDiferenciaDecimal()));
        assertNull(controlador.obtenerTurnoCajaAbierto());
        assertNull(controlador.obtenerEfectivoEsperadoEnCajaAbierta());

        List<CajaTurno> historial = controlador.obtenerHistorialTurnosCaja(10);
        assertEquals(1, historial.size());
        assertEquals(3, historial.get(0).getCantidadPagosTransferenciaQr());
        assertEquals(0, new BigDecimal("4800.00").compareTo(historial.get(0).getMontoPagosTransferenciaQrDecimal()));

        // 7. Verificar formateo térmico 58mm / 80mm
        String ticketMixtoTxt = controlador.formatearTicketVenta(controlador.buscarVentaPorId(vMixta.getIdVenta()));
        assertTrue(ticketMixtoTxt.contains("Pagos (MIXTO):"));
        assertTrue(ticketMixtoTxt.contains("MERCADO PAGO QR"));
        String reciboTxt = controlador.formatearReciboFiado(reciboFiado, carlos.getNombreCompleto());
        assertTrue(reciboTxt.contains("RECIBO CUENTA CORRIENTE"));
        String arqueoTxt = controlador.formatearResumenArqueo(controlador.calcularArqueoTurno(cerrado.getIdTurno()));
        assertTrue(arqueoTxt.contains("ARQUEO DE CAJA"));
        assertTrue(arqueoTxt.contains("Transf./QR (3 pago/s)"));
    }

    @Test
    @DisplayName("Restauración de backup rechaza archivos inválidos o esquemas ajenos y restaura backups compatibles")
    void validacionYRestauracionSeguraDeBackups() throws Exception {
        // 1. Archivo de texto falso con extensión .db -> rechazado por firma mágica
        File archivoFalso = carpetaTemporal.resolve("falso.db").toFile();
        Files.writeString(archivoFalso.toPath(),
                "Este archivo no es SQLite pero supera 100 bytes para probar el chequeo estricto de cabecera magica SQLite format 3.",
                StandardCharsets.UTF_8);
        assertTrue(controlador.validarBackupCompatible(archivoFalso).startsWith("ERROR:"));
        assertTrue(controlador.restaurarBackupDesdeArchivo(archivoFalso).startsWith("ERROR:"));

        // 2. Base SQLite real pero de otro sistema (sin las tablas del almacén) -> rechazada
        File sqliteAjeno = carpetaTemporal.resolve("otro_sistema.db").toFile();
        try (Connection connAjena = DriverManager.getConnection("jdbc:sqlite:" + sqliteAjeno.getAbsolutePath());
             Statement st = connAjena.createStatement()) {
            st.execute("CREATE TABLE OTRA_TABLA (id INTEGER PRIMARY KEY, dato TEXT)");
        }
        String rtaAjeno = controlador.validarBackupCompatible(sqliteAjeno);
        assertTrue(rtaAjeno.startsWith("ERROR:"));
        assertTrue(rtaAjeno.contains("falta la tabla obligatoria"));

        // 3. Crear estado A en BD actual y sacar backup válido
        assertTrue(controlador.guardarProducto("7795001", "Producto Snapshot A", "Almacén", 1500.00, 12.0, 2.0, false).startsWith("OK:"));
        File backupSnapshotA = controlador.ejecutarBackupAhora();
        assertNotNull(backupSnapshotA);
        assertEquals("OK", controlador.validarBackupCompatible(backupSnapshotA));

        // Copiar backup fuera de backups/ para simular restauración desde otra ruta
        File archivoParaRestaurar = carpetaTemporal.resolve("backup_copia_externa.db").toFile();
        Files.copy(backupSnapshotA.toPath(), archivoParaRestaurar.toPath());

        // 4. Modificar la BD actual agregando un producto posterior B
        assertTrue(controlador.guardarProducto("7795002", "Producto Posterior B", "Almacén", 2200.00, 5.0, 1.0, false).startsWith("OK:"));
        assertNotNull(controlador.buscarProductoPorCodigo("7795002"));

        // 5. Restaurar backup A -> debe volver al estado exacto de A y dejar respaldo preventivo pre_restore
        String rtaRestore = controlador.restaurarBackupDesdeArchivo(archivoParaRestaurar);
        assertTrue(rtaRestore.startsWith("OK:"), "Debe restaurar correctamente: " + rtaRestore);

        assertNotNull(controlador.buscarProductoPorCodigo("7795001"));
        assertNull(controlador.buscarProductoPorCodigo("7795002"), "El producto posterior al backup no debe existir tras restaurar");

        File[] preRestores = carpetaTemporal.resolve("bd").resolve("backups").toFile()
                .listFiles((dir, name) -> name.startsWith("almacen_pre_restore_") && name.endsWith(".db"));
        assertNotNull(preRestores);
        assertTrue(preRestores.length >= 1, "Debe haberse generado un respaldo preventivo antes de restaurar");
    }

    @Test
    @DisplayName("Rol ENCARGADO y eliminación robusta de productos (permisos, bloqueo en carrito, preservación de historial y reactivación)")
    void rolEncargadoYEliminacionRobustaDeProductos() {
        // 1. Crear usuarios ENCARGADO y CAJERO
        assertTrue(controlador.crearUsuario("enc1", "Sofía Encargada", Usuario.ROL_ENCARGADO, "4321".toCharArray()).startsWith("OK:"));
        assertTrue(controlador.crearUsuario("caj1", "Pedro Cajero", Usuario.ROL_CAJERO, "1111".toCharArray()).startsWith("OK:"));

        Usuario encargado = controlador.iniciarSesion("enc1", "4321".toCharArray());
        assertNotNull(encargado);
        assertEquals(Usuario.ROL_ENCARGADO, encargado.getRol());
        assertTrue(encargado.esEncargado());
        assertFalse(encargado.esAdmin());
        assertTrue(controlador.puedeGestionarProductosActual());
        assertFalse(controlador.esAdminActual());

        // Encargado da de alta producto, actualiza precio y carga stock
        assertTrue(controlador.guardarProducto("7798001", "Aceite Girasol 900ml", "Almacén", 2500.00, 10.0, 2.0, false).startsWith("OK:"));
        assertTrue(controlador.cargarStockManual("7798001", 5.0, "Reposición").startsWith("OK:"));

        // Registrar una venta histórica para comprobar que la baja lógica no rompe FK ni historial
        controlador.iniciarNuevaVenta();
        assertTrue(controlador.escanearProductoEnVenta("7798001", 2).startsWith("OK:"));
        Venta ventaHistorica = controlador.confirmarYFinalizarVenta("EFECTIVO");
        assertNotNull(ventaHistorica);

        // 2. Cajero NO puede eliminar productos
        Usuario cajero = controlador.iniciarSesion("caj1", "1111".toCharArray());
        assertNotNull(cajero);
        assertFalse(controlador.puedeGestionarProductosActual());
        assertTrue(controlador.eliminarProducto("7798001", "Intento sin permiso").startsWith("ERROR:"));

        // 3. Encargado intenta eliminar mientras el producto está en el carrito -> debe bloquearse
        controlador.iniciarSesion("enc1", "4321".toCharArray());
        controlador.iniciarNuevaVenta();
        assertTrue(controlador.escanearProductoEnVenta("7798001", 1).startsWith("OK:"));
        assertTrue(controlador.eliminarProducto("7798001", "Discontinuado").startsWith("ERROR:"));

        // Motivo insuficiente -> rechazado
        controlador.iniciarNuevaVenta();
        assertTrue(controlador.eliminarProducto("7798001", "no").startsWith("ERROR:"));

        // 4. Eliminación robusta válida por ENCARGADO
        assertTrue(controlador.eliminarProducto("7798001", "Producto discontinuado por proveedor").startsWith("OK:"));
        assertNull(controlador.buscarProductoPorCodigo("7798001"));
        assertTrue(controlador.obtenerCatalogoProductos().isEmpty());

        // No se puede vender ni cargar stock a un producto eliminado
        assertTrue(controlador.escanearProductoEnVenta("7798001", 1).startsWith("ERROR:"));
        assertTrue(controlador.cargarStockManual("7798001", 2.0, "Intento").startsWith("ERROR:"));

        // El historial de ventas previas sigue intacto
        Venta recuperada = controlador.buscarVentaPorId(ventaHistorica.getIdVenta());
        assertNotNull(recuperada);
        assertEquals(1, recuperada.getDetalles().size());
        assertEquals("Aceite Girasol 900ml", recuperada.getDetalles().get(0).getNombreProducto());

        // 5. Volver a dar de alta el mismo código lo reactiva limpiamente
        String rtaReactiva = controlador.guardarProducto("7798001", "Aceite Girasol 900ml Nuevo", "Almacén", 2900.00, 8.0, 2.0, false);
        assertTrue(rtaReactiva.startsWith("OK:"));
        assertTrue(rtaReactiva.contains("reactivado"));
        Producto reactivado = controlador.buscarProductoPorCodigo("7798001");
        assertNotNull(reactivado);
        assertTrue(reactivado.isActivo());
        assertEquals(0, new BigDecimal("2900.00").compareTo(reactivado.getPrecioUnitarioDecimal()));
    }
}
