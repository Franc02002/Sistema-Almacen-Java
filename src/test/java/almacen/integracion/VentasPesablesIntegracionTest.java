package almacen.integracion;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.modelo.Producto;
import almacen.modelo.Venta;
import java.io.File;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de integración con SQLite temporal aislada ({@link TempDir}) para validar
 * ventas mixtas (unidades + pesables), actualización de fecha real, backups WAL y Rollback ACID.
 */
class VentasPesablesIntegracionTest {

    @TempDir
    Path carpetaTemporal;

    private ControladorAlmacen controlador;

    @BeforeEach
    void setUp() {
        ConexionBD.configurarCarpetaDatos(carpetaTemporal.toString());
        ConexionBD.inicializarBaseDeDatos();
        controlador = new ControladorAlmacen();
    }

    @AfterEach
    void tearDown() {
        ConexionBD.cerrarConexion();
    }

    @Test
    @DisplayName("Venta mixta persiste ticket con fecha actual y descuenta fracción exacta en kilos")
    void ventaMixtaDescuentaKilosExactosYActualizaFecha() {
        controlador.guardarProducto("7790001001015", "Yerba Mate 1Kg", "Almacén", 4000.00, 30.0, 5.0);
        controlador.guardarProducto("2000001000250", "Asado Especial", "Carnicería", 10000.00, 10.0, 2.0);

        assertEquals(0.2500, controlador.calcularKilosDesdeMonto(2500.00, 10000.00), 0.0001);
        assertEquals(250, controlador.calcularGramosDesdeMonto(2500.00, 10000.00));

        controlador.iniciarNuevaVenta();
        // Simular carrito creado el día anterior
        controlador.getVentaEnCurso().setFechaHora(Timestamp.valueOf(LocalDateTime.now().minusDays(1)));

        assertTrue(controlador.escanearProductoEnVenta("7790001001015", 2).startsWith("OK:"));
        assertTrue(controlador.agregarProductoPesablePorMonto("2000001000250", 2500.00).startsWith("OK:"));

        Venta ticket = controlador.confirmarYFinalizarVenta("EFECTIVO");
        assertNotNull(ticket);
        assertTrue(ticket.getIdVenta() > 0);
        assertEquals(10500.00, ticket.getMontoTotal(), 0.01);
        assertEquals(LocalDate.now(), ticket.getFechaHora().toLocalDateTime().toLocalDate(),
                "La fecha de la venta debe actualizarse al instante real de confirmación");

        Producto yerbaPost = controlador.buscarProductoPorCodigo("7790001001015");
        Producto asadoPost = controlador.buscarProductoPorCodigo("2000001000250");
        assertEquals(28.0, yerbaPost.getStockActual(), 0.0001);
        assertEquals(9.7500, asadoPost.getStockActual(), 0.0001);
    }

    @Test
    @DisplayName("Falta de stock en el segundo ítem ejecuta Rollback completo sin descontar el primero")
    void rollbackAtomicoAnteFaltaDeStockEnSegundoProducto() {
        controlador.guardarProducto("779100", "Aceite Girasol", "Almacén", 2000.00, 10.0, 2.0);
        controlador.guardarProducto("779200", "Azucar 1Kg", "Almacén", 1200.00, 2.0, 1.0);

        controlador.iniciarNuevaVenta();
        assertTrue(controlador.escanearProductoEnVenta("779100", 3).startsWith("OK:"));
        assertTrue(controlador.escanearProductoEnVenta("779200", 2).startsWith("OK:"));

        // Simular que el stock del segundo producto se agotó antes de confirmar el cobro
        controlador.guardarProducto("779200", "Azucar 1Kg", "Almacén", 1200.00, 1.0, 1.0);

        Venta fallida = controlador.confirmarYFinalizarVenta("EFECTIVO");
        assertNull(fallida, "La venta debe abortarse devolviendo null cuando falla el stock de un renglón");

        Producto aceitePost = controlador.buscarProductoPorCodigo("779100");
        assertEquals(10.0, aceitePost.getStockActual(), 0.0001,
                "El Rollback debe dejar intacto el stock del primer producto");
        assertTrue(controlador.obtenerUltimasVentas(10).isEmpty(),
                "No debe quedar ningún ticket huérfano registrado en la tabla VENTA");
    }

    @Test
    @DisplayName("Respaldo automático SQLite genera archivo .db consistente en subcarpeta backups")
    void backupAutomaticoSqliteGeneraArchivoValido() {
        controlador.guardarProducto("779300", "Harina 000", "Almacén", 1100.00, 20.0, 5.0);

        File backup = ConexionBD.realizarBackupAutomatico();
        assertNotNull(backup);
        assertTrue(backup.exists());
        assertTrue(backup.length() > 0);
        assertEquals("backups", backup.getParentFile().getName());
    }
}
