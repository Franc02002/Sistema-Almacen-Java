package almacen.integracion;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.dao.MetricaDAO;
import almacen.dao.VentaDAO;
import almacen.modelo.DetalleVenta;
import almacen.modelo.Venta;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de integración sobre consultas analíticas de {@link MetricaDAO} y actualización
 * masiva de precios por categoría.
 */
class MetricaDAOIntegracionTest {

    @TempDir
    Path carpetaTemporal;

    private ControladorAlmacen controlador;
    private VentaDAO ventaDAO;
    private MetricaDAO metricaDAO;

    @BeforeEach
    void setUp() {
        ConexionBD.configurarCarpetaDatos(carpetaTemporal.toString());
        ConexionBD.inicializarBaseDeDatos();
        controlador = new ControladorAlmacen();
        ventaDAO = new VentaDAO();
        metricaDAO = new MetricaDAO();
    }

    @AfterEach
    void tearDown() {
        ConexionBD.cerrarConexion();
    }

    @Test
    @DisplayName("Recaudación diaria incluye ventas a las 23:59:59.950 y separa exactamente medianoche del día siguiente")
    void recaudacionDiariaRespetaFronteraDeMedianocheConMilisegundos() {
        controlador.guardarProducto("779700", "Fideos Tallarin", "Almacén", 1500.00, 40.0, 5.0);

        LocalDate dia15 = LocalDate.of(2025, 6, 15);
        LocalDate dia16 = LocalDate.of(2025, 6, 16);

        // Venta en el último décimo de segundo del 15/06 ($3000)
        Venta vFinDia15 = new Venta();
        vFinDia15.setFechaHora(Timestamp.valueOf(LocalDateTime.of(2025, 6, 15, 23, 59, 59, 950_000_000)));
        vFinDia15.setMetodoPago("EFECTIVO");
        vFinDia15.getDetalles().add(new DetalleVenta("779700", "Fideos Tallarin", "Almacén", 2, 1500.00));
        vFinDia15.recalcularTotales();
        assertTrue(ventaDAO.registrarVentaTransaccional(vFinDia15) > 0);

        // Venta exactamente a las 00:00:00.000 del 16/06 ($1500)
        Venta vInicioDia16 = new Venta();
        vInicioDia16.setFechaHora(Timestamp.valueOf(LocalDateTime.of(2025, 6, 16, 0, 0, 0, 0)));
        vInicioDia16.setMetodoPago("EFECTIVO");
        vInicioDia16.getDetalles().add(new DetalleVenta("779700", "Fideos Tallarin", "Almacén", 1, 1500.00));
        vInicioDia16.recalcularTotales();
        assertTrue(ventaDAO.registrarVentaTransaccional(vInicioDia16) > 0);

        assertEquals(3000.00, metricaDAO.obtenerMontoTotalDiario(dia15), 0.01);
        assertEquals(1500.00, metricaDAO.obtenerMontoTotalDiario(dia16), 0.01);
        assertEquals(4500.00, metricaDAO.obtenerMontoTotalMensual(dia15), 0.01);
    }

    @Test
    @DisplayName("Actualización masiva de precios por categoría aplica porcentaje transaccional y rechaza rebajas >= 100%")
    void actualizacionMasivaPreciosPorCategoria() {
        controlador.guardarProducto("779801", "Gaseosa Cola 2L", "Gaseosas", 2000.00, 15.0, 3.0);
        controlador.guardarProducto("779802", "Gaseosa Lima 2L", "Gaseosas", 1800.00, 15.0, 3.0);
        controlador.guardarProducto("779803", "Agua Mineral 2L", "Jugos", 1000.00, 15.0, 3.0);

        String okAumento = controlador.actualizarPreciosPorCategoria("Gaseosas", 10.0, true);
        assertTrue(okAumento.startsWith("OK:"));
        assertEquals(2200.00, controlador.buscarProductoPorCodigo("779801").getPrecioUnitario(), 0.01);
        assertEquals(1980.00, controlador.buscarProductoPorCodigo("779802").getPrecioUnitario(), 0.01);
        assertEquals(1000.00, controlador.buscarProductoPorCodigo("779803").getPrecioUnitario(), 0.01);

        String errorRebajaTotal = controlador.actualizarPreciosPorCategoria("Gaseosas", 100.0, false);
        assertTrue(errorRebajaTotal.startsWith("ERROR:"));
        assertEquals(2200.00, controlador.buscarProductoPorCodigo("779801").getPrecioUnitario(), 0.01);
    }
}
