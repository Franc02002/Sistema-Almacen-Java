package almacen.integracion;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.PagoDeuda;
import almacen.modelo.Venta;
import java.nio.file.Path;
import java.util.List;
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
 * Tests de integración sobre Cuentas Corrientes ("Fiado") e imputación transaccional FIFO
 * de pagos parciales y totales sobre tickets pendientes.
 */
class CuentasCorrientesIntegracionTest {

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
    @DisplayName("Pagos parciales saldan tickets en orden FIFO y rechazan montos mayores a la deuda")
    void imputacionFifoDePagosParcialesYCierreDeDeuda() {
        controlador.guardarProducto("779500", "Leche Entera 1L", "Lácteos", 1000.00, 50.0, 5.0);
        assertTrue(controlador.registrarNuevoClienteDeudor(
                "Juan Perez", "30111222", "2984001122", "San Martin 123").startsWith("OK:"));

        List<ClienteDeudor> clientes = controlador.obtenerClientesConDeuda();
        assertEquals(1, clientes.size());
        int idJuan = clientes.get(0).getIdCliente();

        // Ticket #1 (más antiguo): $1000.00 al FIADO
        controlador.iniciarNuevaVenta();
        controlador.escanearProductoEnVenta("779500", 1);
        Venta t1 = controlador.confirmarYFinalizarVenta("FIADO", Integer.valueOf(idJuan));
        assertNotNull(t1);

        // Ticket #2 (más reciente): $2000.00 al FIADO
        controlador.iniciarNuevaVenta();
        controlador.escanearProductoEnVenta("779500", 2);
        Venta t2 = controlador.confirmarYFinalizarVenta("FIADO", Integer.valueOf(idJuan));
        assertNotNull(t2);

        ClienteDeudor estadoInicial = controlador.buscarClientePorId(idJuan);
        assertEquals(3000.00, estadoInicial.getDeudaTotalActual(), 0.01);
        assertEquals(2, estadoInicial.getCantidadTicketsPendientes());

        // 1) Pago parcial de $1500.00 -> debe saldar Ticket #1 ($1000) y dejar Ticket #2 en $1500
        PagoDeuda pago1 = controlador.registrarPagoDeudaCliente(idJuan, 1500.00, "EFECTIVO", "Entrega parcial");
        assertNotNull(pago1);
        assertEquals(3000.00, pago1.getSaldoAnterior(), 0.01);
        assertEquals(1500.00, pago1.getSaldoRestante(), 0.01);

        List<Venta> pendientesTrasPago1 = controlador.obtenerTicketsPendientesDeCliente(idJuan);
        assertEquals(1, pendientesTrasPago1.size());
        assertEquals(t2.getIdVenta(), pendientesTrasPago1.get(0).getIdVenta());
        assertEquals(1500.00, pendientesTrasPago1.get(0).getSaldoPendiente(), 0.01);

        // 2) Intentar pagar $2000.00 cuando solo debe $1500.00 -> debe rechazarse (Rollback)
        PagoDeuda pagoExcesivo = controlador.registrarPagoDeudaCliente(idJuan, 2000.00, "EFECTIVO", "Exceso");
        assertNull(pagoExcesivo);
        assertEquals(1500.00, controlador.buscarClientePorId(idJuan).getDeudaTotalActual(), 0.01);

        // 3) Cancelar el saldo exacto restante ($1500.00)
        PagoDeuda pagoFinal = controlador.registrarPagoDeudaCliente(idJuan, 1500.00, "TRANSFERENCIA", "Cancelación");
        assertNotNull(pagoFinal);
        assertEquals(0.00, pagoFinal.getSaldoRestante(), 0.01);

        ClienteDeudor estadoFinal = controlador.buscarClientePorId(idJuan);
        assertEquals(0.00, estadoFinal.getDeudaTotalActual(), 0.01);
        assertEquals(0, estadoFinal.getCantidadTicketsPendientes());
        assertEquals(2, controlador.obtenerHistorialPagosDeCliente(idJuan).size());
    }
}
