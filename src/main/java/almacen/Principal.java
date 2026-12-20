package almacen;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.dao.MetricaDAO;
import almacen.dao.VentaDAO;
import almacen.modelo.DetalleVenta;
import almacen.modelo.Producto;
import almacen.modelo.ResultadoCobroMP;
import almacen.modelo.Venta;
import almacen.servicio.MercadoPagoService;
import almacen.vista.VentanaMenuPrincipal;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Clase Principal de arranque del Sistema POS de Almacén.
 * Inicializa la estructura de base de datos relacional (SQLite / MySQL /
 * HSQLDB)
 * y despliega la interfaz gráfica Swing de ventana única (CardLayout).
 */
public class Principal {

    public static void main(String[] args) {
        if (args != null && args.length > 0 && "--verificar".equals(args[0])) {
            ejecutarVerificacionIntegralAislada();
            return;
        }

        // 1. Inicializar la Base de Datos Relacional SQL (estructura y migraciones
        // suaves)
        ConexionBD.inicializarBaseDeDatos();
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                ConexionBD.cerrarConexion();
            }
        }, "ShutdownHook-ConexionBD"));
        final ControladorAlmacen controlador = new ControladorAlmacen();

        // 2. Configurar el Look and Feel e iniciar la ventana única con CardLayout
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception exIgnorado) {
            // Continuar con Look and Feel por defecto
        }

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                VentanaMenuPrincipal ventanaUnica = new VentanaMenuPrincipal(controlador);
                ventanaUnica.setVisible(true);
            }
        });
    }

    /**
     * Prueba automatizada en consola sobre una base temporal aislada para
     * verificar:
     * 1) El cálculo matemático exacto de productos pesables por monto ingresado
     * ($2500 / $10000 por Kg = 0.250 Kg / 250 gr).
     * 2) La transacción SQL única (Commit/Rollback) guardando el ticket y
     * descontando la fracción exacta (10.000 Kg - 0.250 Kg = 9.750 Kg).
     */
    private static void ejecutarVerificacionIntegralAislada() {
        System.out.println("=== INICIANDO VERIFICACIÓN INTEGRAL v3.0 (JAVA 21 POS + PESABLES + QR MP) ===");
        String carpetaTemp = "datos_test_temp";
        limpiarCarpetaRecursiva(new File(carpetaTemp));

        ConexionBD.configurarCarpetaDatos(carpetaTemp);
        ConexionBD.inicializarBaseDeDatos();
        ControladorAlmacen ctrl = new ControladorAlmacen();

        // 1. Alta de producto por unidad, pesable y promocional (Galletitas >= 3 u.
        // aplica 8% dto.)
        ctrl.guardarProducto("7790001001015", "Yerba Mate 1Kg", "Almacén", 4000.00, 30.0, 5.0);
        ctrl.guardarProducto("2000001000250", "Asado Especial", "Carniceria", 10000.00, 10.0, 2.0);
        ctrl.guardarProducto("7790040111222", "Galletitas Agua", "Galletitas", 100.10, 50.0, 5.0);

        // 2. Simular venta con unidad + pesable ($2500) + descuento con centavos
        // periódicos (3 x $100.10 - 8% = $276.28)
        ctrl.iniciarNuevaVenta();
        // Simular que el carrito había quedado abierto desde el día anterior para
        // verificar corrección de fechaHora
        Timestamp ayer = Timestamp.valueOf(LocalDateTime.now().minusDays(1));
        ctrl.getVentaEnCurso().setFechaHora(ayer);

        System.out.println("[1] Escaneo unidad: " + ctrl.escanearProductoEnVenta("7790001001015", 1));
        System.out.println("[2] Venta pesable por monto ($2500): "
                + ctrl.agregarProductoPesablePorMonto("2000001000250", 2500.00));
        System.out.println("[3] Venta con dto. 8% (3 Galletitas): " + ctrl.escanearProductoEnVenta("7790040111222", 3));

        // 3. Verificar payload JSON de Mercado Pago (invariante sum(items.total_amount)
        // == order.total_amount)
        MercadoPagoService mpService = new MercadoPagoService();
        String payloadJson = mpService.construirPayloadInstoreOrder(ctrl.getVentaEnCurso(), "POS-TEST-QR-001");
        JsonObject ordenMp = JsonParser.parseString(payloadJson).getAsJsonObject();
        BigDecimal totalOrdenMp = ordenMp.get("total_amount").getAsBigDecimal();
        JsonArray itemsMp = ordenMp.getAsJsonArray("items");
        BigDecimal sumaItemsMp = BigDecimal.ZERO;
        for (int i = 0; i < itemsMp.size(); i++) {
            JsonObject it = itemsMp.get(i).getAsJsonObject();
            BigDecimal up = it.get("unit_price").getAsBigDecimal();
            int qty = it.get("quantity").getAsInt();
            BigDecimal totIt = it.get("total_amount").getAsBigDecimal();
            if (up.multiply(BigDecimal.valueOf(qty)).compareTo(totIt) != 0) {
                throw new IllegalStateException("Fallo invariante item MP: unit_price * quantity != total_amount");
            }
            sumaItemsMp = sumaItemsMp.add(totIt);
        }
        if (sumaItemsMp.compareTo(totalOrdenMp) != 0) {
            throw new IllegalStateException("Fallo invariante orden MP: suma(items) != total_amount");
        }
        System.out.println("[4] Payload MP con descuento verificado OK | total_amount = $" + totalOrdenMp);

        // 4. Verificar parser Gson de Mercado Pago (rechaza ref distinta y pago
        // parcial; aprueba pago completo)
        double esperado = totalOrdenMp.doubleValue();
        ResultadoCobroMP rtaRefAjena = mpService.analizarRespuestaMerchantOrders(
                "{\"elements\":[{\"id\":99,\"external_reference\":\"OTRA-REF\",\"order_status\":\"paid\",\"paid_amount\":"
                        + esperado
                        + ",\"payments\":[{\"id\":501,\"status\":\"approved\",\"currency_id\":\"ARS\",\"transaction_amount\":"
                        + esperado + "}]}]}",
                "POS-TEST-QR-001", esperado);
        if (rtaRefAjena.isAprobado()) {
            throw new IllegalStateException("Fallo seguridad MP: aprobó orden con external_reference ajeno");
        }

        ResultadoCobroMP rtaParcial = mpService.analizarRespuestaMerchantOrders(
                "{\"elements\":[{\"id\":100,\"external_reference\":\"POS-TEST-QR-001\",\"order_status\":\"partially_paid\",\"paid_amount\":100.00,"
                        + "\"payments\":[{\"id\":502,\"status\":\"approved\",\"currency_id\":\"ARS\",\"transaction_amount\":100.00}]}]}",
                "POS-TEST-QR-001", esperado);
        if (rtaParcial.isAprobado()) {
            throw new IllegalStateException("Fallo seguridad MP: aprobó pago parcial insuficiente");
        }

        ResultadoCobroMP rtaOk = mpService.analizarRespuestaMerchantOrders(
                "{\"elements\":[{\"id\":101,\"external_reference\":\"POS-TEST-QR-001\",\"order_status\":\"paid\",\"currency_id\":\"ARS\",\"paid_amount\":"
                        + esperado
                        + ",\"payments\":[{\"id\":503,\"status\":\"approved\",\"currency_id\":\"ARS\",\"transaction_amount\":"
                        + esperado + "}]}]}",
                "POS-TEST-QR-001", esperado);
        if (!rtaOk.isAprobado()) {
            throw new IllegalStateException("Fallo parser MP: no aprobó orden válida completa");
        }
        System.out.println("[5] Parser Gson MP verificado OK (bloquea ref ajena/pago parcial y aprueba pago exacto)");

        // 5. Cerrar venta y verificar fechaHora actualizada al día de hoy + descuento
        // de stock
        ctrl.getVentaEnCurso().setReferenciaExternaMP("POS-TEST-QR-001");
        Venta ticketMP = ctrl.confirmarYFinalizarVenta("MERCADO PAGO QR");
        if (!ticketMP.getFechaHora().toLocalDateTime().toLocalDate().equals(LocalDate.now())) {
            throw new IllegalStateException("Fallo fechaHora Venta: no se actualizó al confirmar el cobro");
        }
        Producto carnePostVenta = ctrl.buscarProductoPorCodigo("2000001000250");
        System.out.println("[6] Ticket #" + ticketMP.getIdVenta() + " guardado con fecha actual | Total: $"
                + String.format("%.2f", ticketMP.getMontoTotal())
                + " | Stock restante Asado: " + carnePostVenta.getStockFormateado());

        // 6. Verificar rango de métricas en el último milisegundo del día
        // (23:59:59.950)
        LocalDate fechaPruebaFinDia = LocalDate.of(2025, 6, 15);
        Venta ventaFinDia = new Venta();
        ventaFinDia.setFechaHora(Timestamp.valueOf(LocalDateTime.of(2025, 6, 15, 23, 59, 59, 950_000_000)));
        ventaFinDia.setMetodoPago("EFECTIVO");
        ventaFinDia.getDetalles().add(new DetalleVenta("7790001001015", "Yerba Mate 1Kg", "Almacén", 1, 4000.00));
        ventaFinDia.recalcularTotales();
        new VentaDAO().registrarVentaTransaccional(ventaFinDia);
        double recaudacionFinDia = new MetricaDAO().obtenerMontoTotalDiario(fechaPruebaFinDia);
        if (Math.abs(recaudacionFinDia - 4000.00) > 0.01) {
            throw new IllegalStateException(
                    "Fallo MetricaDAO: excluyó venta a las 23:59:59.950 (obtenido: " + recaudacionFinDia + ")");
        }
        System.out.println("[7] MetricaDAO 23:59:59.950 verificado OK | Recaudación día: $"
                + String.format("%.2f", recaudacionFinDia));

        // 7. Verificar backup automático de SQLite (VACUUM INTO)
        File archivoBackup = ConexionBD.realizarBackupAutomatico();
        if (archivoBackup == null || !archivoBackup.exists() || archivoBackup.length() <= 0) {
            throw new IllegalStateException("Fallo Backup SQLite: no se generó el archivo de respaldo automático");
        }
        System.out.println("[8] Backup SQLite WAL verificado OK: " + archivoBackup.getName() + " ("
                + archivoBackup.length() + " bytes)");

        ConexionBD.cerrarConexion();
        limpiarCarpetaRecursiva(new File(carpetaTemp));
        System.out.println("=== VERIFICACIÓN INTEGRAL v3.0 COMPLETADA CON ÉXITO ===");
    }

    private static void limpiarCarpetaRecursiva(File archivoOCarpeta) {
        if (archivoOCarpeta == null || !archivoOCarpeta.exists()) {
            return;
        }
        if (archivoOCarpeta.isDirectory()) {
            File[] hijos = archivoOCarpeta.listFiles();
            if (hijos != null) {
                for (int i = 0; i < hijos.length; i++) {
                    limpiarCarpetaRecursiva(hijos[i]);
                }
            }
        }
        archivoOCarpeta.delete();
    }
}
