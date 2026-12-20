package almacen;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.vista.VentanaMenuPrincipal;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Clase Principal de arranque del Sistema POS de Almacén (Java 21).
 * Inicializa la estructura de base de datos relacional, registra el cierre
 * limpio
 * con respaldo automático y despliega la interfaz gráfica Swing en el EDT.
 */
public class Principal {

    public static void main(String[] args) {
        // 1. Inicializar la Base de Datos Relacional SQL (estructura, migraciones y
        // backup inicial)
        ConexionBD.inicializarBaseDeDatos();
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                ConexionBD.cerrarConexion();
            }
        }, "ShutdownHook-ConexionBD"));

        final ControladorAlmacen controlador = new ControladorAlmacen();

        // 2. Configurar el Look and Feel e iniciar la ventana única con CardLayout en
        // el EDT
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
}
