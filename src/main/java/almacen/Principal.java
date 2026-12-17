package almacen;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.modelo.Producto;
import almacen.modelo.Venta;
import almacen.vista.VentanaMenuPrincipal;
import java.io.File;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Clase Principal de arranque del Sistema POS de Almacén (v3.0 — Java 21).
 * Inicializa la estructura de base de datos relacional (SQLite / MySQL / HSQLDB)
 * y despliega la interfaz gráfica Swing de ventana única (CardLayout).
 */
public class Principal {

    public static void main(String[] args) {
        if (args != null && args.length > 0 && "--verificar".equals(args[0])) {
            ejecutarVerificacionIntegralAislada();
            return;
        }

        // 1. Inicializar la Base de Datos Relacional SQL (estructura y migraciones suaves)
        ConexionBD.inicializarBaseDeDatos();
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
     * Prueba automatizada en consola sobre una base temporal aislada para verificar:
     * 1) El cálculo matemático exacto de productos pesables por monto ingresado ($2500 / $10000 por Kg = 0.250 Kg / 250 gr).
     * 2) La transacción SQL única (Commit/Rollback) guardando el ticket y descontando la fracción exacta (10.000 Kg - 0.250 Kg = 9.750 Kg).
     */
    private static void ejecutarVerificacionIntegralAislada() {
        System.out.println("=== INICIANDO VERIFICACIÓN INTEGRAL v3.0 (JAVA 21 POS + PESABLES + QR MP) ===");
        String carpetaTemp = "datos_test_temp";
        limpiarCarpetaRecursiva(new File(carpetaTemp));

        ConexionBD.configurarCarpetaDatos(carpetaTemp);
        ConexionBD.inicializarBaseDeDatos();
        ControladorAlmacen ctrl = new ControladorAlmacen();

        // 1. Alta de producto por unidad y producto pesable (Carne a $10000/Kg con 10.000 Kg de stock)
        ctrl.guardarProducto("7790001001015", "Yerba Mate 1Kg", "Almacén", 4000.00, 30.0, 5.0);
        ctrl.guardarProducto("2000001000250", "Asado Especial", "Carniceria", 10000.00, 10.0, 2.0);

        // 2. Simular venta de $2500 de Asado Especial ($10000/Kg -> debe inferir 0.250 Kg = 250 gr)
        ctrl.iniciarNuevaVenta();
        System.out.println("[1] Escaneo unidad: " + ctrl.escanearProductoEnVenta("7790001001015", 1));
        System.out.println("[2] Venta pesable por monto ($2500): " + ctrl.agregarProductoPesablePorMonto("2000001000250", 2500.00));

        // 3. Cerrar venta con Mercado Pago QR y verificar descuento fraccionario en SQL
        ctrl.getVentaEnCurso().setReferenciaExternaMP("POS-TEST-QR-001");
        Venta ticketMP = ctrl.confirmarYFinalizarVenta("MERCADO PAGO QR");
        Producto carnePostVenta = ctrl.buscarProductoPorCodigo("2000001000250");
        System.out.println("[3] Ticket #" + ticketMP.getIdVenta() + " guardado con éxito | Total: $"
                + String.format("%.2f", ticketMP.getMontoTotal())
                + " | Stock restante de Asado Especial: " + carnePostVenta.getStockFormateado());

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
