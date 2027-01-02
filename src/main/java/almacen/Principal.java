package almacen;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.vista.DialogoLogin;
import almacen.vista.EstiloUI;
import almacen.vista.VentanaMenuPrincipal;
import javax.swing.SwingUtilities;

/**
 * Clase Principal de arranque del Sistema POS de Almacén v1.0 (Java 21).
 * Inicializa la base de datos SQL, aplica FlatLaf según la configuración del comercio,
 * autentica al usuario (ADMIN / CAJERO) y despliega la ventana principal en el EDT.
 */
public class Principal {

    public static void main(String[] args) {
        ConexionBD.inicializarBaseDeDatos();
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                ConexionBD.cerrarConexion();
            }
        }, "ShutdownHook-ConexionBD"));

        final ControladorAlmacen controlador = new ControladorAlmacen();
        EstiloUI.aplicarLookAndFeel(controlador.getConfiguracionNegocio().getTemaUi());

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                DialogoLogin login = new DialogoLogin(null, controlador);
                login.setVisible(true);
                if (!login.isAutenticado()) {
                    ConexionBD.cerrarConexion();
                    System.exit(0);
                    return;
                }
                VentanaMenuPrincipal ventanaUnica = new VentanaMenuPrincipal(controlador);
                ventanaUnica.setVisible(true);
            }
        });
    }
}
