package almacen.vista;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.JTableHeader;

/**
 * Clase utilitaria de diseño visual optimizada para pantallas de notebooks de 14" o más
 * (resoluciones efectivas desde 1280x720 / 1366x768 con escalado DPI de Windows 100%-150%).
 */
public class EstiloUI {

    public static final Color COLOR_FONDO_VENTANA = new Color(242, 245, 250);
    public static final Color COLOR_ENCABEZADO = new Color(21, 47, 84);
    public static final Color COLOR_BOTON_PRIMARIO = new Color(25, 118, 210);
    public static final Color COLOR_BOTON_EXITO = new Color(46, 125, 50);
    public static final Color COLOR_BOTON_PELIGRO = new Color(198, 40, 40);
    public static final Color COLOR_BOTON_ADVERTENCIA = new Color(230, 81, 0);
    public static final Color COLOR_BOTON_MORADO = new Color(106, 27, 154);
    public static final Color COLOR_BOTON_NEUTRO = new Color(69, 90, 100);
    public static final Color COLOR_BOTON_VOLVER = new Color(255, 193, 7);

    // Fuentes calibradas para alta legibilidad sin desbordar pantallas de 14 pulgadas
    public static final Font FUENTE_TITULO_MENU = new Font("SansSerif", Font.BOLD, 26);
    public static final Font FUENTE_TITULO = new Font("SansSerif", Font.BOLD, 21);
    public static final Font FUENTE_SUBTITULO = new Font("SansSerif", Font.BOLD, 16);
    public static final Font FUENTE_ETIQUETA = new Font("SansSerif", Font.BOLD, 14);
    public static final Font FUENTE_BOTON_GRANDE = new Font("SansSerif", Font.BOLD, 16);
    public static final Font FUENTE_CAMPO = new Font("SansSerif", Font.PLAIN, 15);
    public static final Font FUENTE_TABLA = new Font("SansSerif", Font.PLAIN, 15);
    public static final Font FUENTE_TOTAL_GIGANTE = new Font("SansSerif", Font.BOLD, 32);

    /**
     * Crea un botón de acción con título destacado y subtítulo descriptivo,
     * calibrado para entrar sin recortes en botoneras de notebooks de 14 pulgadas.
     */
    public static JButton crearBotonGrande(String tituloPrincipal, String descripcionAccion, Color colorFondo) {
        String html = "<html><center><b style='font-size:13pt;'>" + tituloPrincipal + "</b><br>"
                + "<span style='font-size:10pt; font-weight:normal;'>" + descripcionAccion + "</span></center></html>";
        JButton boton = new JButton(html);
        boton.setBackground(colorFondo);
        boton.setForeground(Color.WHITE);
        boton.setFocusPainted(false);
        boton.setOpaque(true);
        boton.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(colorFondo.darker(), 2),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));
        boton.setPreferredSize(new Dimension(190, 60));
        boton.setMinimumSize(new Dimension(140, 54));
        boton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return boton;
    }

    /**
     * Variante amplia para las 6 tarjetas principales del menú de inicio.
     */
    public static JButton crearBotonTarjetaMenu(String tituloPrincipal, String descripcionAccion, Color colorFondo) {
        String html = "<html><center><b style='font-size:15pt;'>" + tituloPrincipal + "</b><br>"
                + "<span style='font-size:11.5pt; font-weight:normal;'>" + descripcionAccion + "</span></center></html>";
        JButton boton = new JButton(html);
        boton.setBackground(colorFondo);
        boton.setForeground(Color.WHITE);
        boton.setFocusPainted(false);
        boton.setOpaque(true);
        boton.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(colorFondo.darker(), 2),
                BorderFactory.createEmptyBorder(10, 14, 10, 14)
        ));
        boton.setPreferredSize(new Dimension(240, 74));
        boton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return boton;
    }

    /**
     * Crea el botón estándar de retroceso ("⬅ VOLVER ATRÁS") para las vistas secundarias.
     */
    public static JButton crearBotonVolver(ActionListener accionVolver) {
        JButton btnVolver = new JButton("⬅ VOLVER");
        btnVolver.setFont(new Font("SansSerif", Font.BOLD, 15));
        btnVolver.setBackground(COLOR_BOTON_VOLVER);
        btnVolver.setForeground(new Color(20, 20, 20));
        btnVolver.setFocusPainted(false);
        btnVolver.setOpaque(true);
        btnVolver.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(215, 155, 0), 2),
                BorderFactory.createEmptyBorder(6, 14, 6, 14)
        ));
        btnVolver.setCursor(new Cursor(Cursor.HAND_CURSOR));
        if (accionVolver != null) {
            btnVolver.addActionListener(accionVolver);
        }
        return btnVolver;
    }

    /**
     * Construye una barra de encabezado elástica: botón Volver en WEST, título en CENTER
     * (evitando colisiones con el extremo derecho en pantallas compactas) y widget opcional en EAST.
     */
    public static JPanel crearBarraEncabezadoSeccion(String tituloSeccion,
                                                     ActionListener accionVolver,
                                                     JComponent componenteDerecha) {
        JPanel banner = new JPanel(new BorderLayout(14, 6));
        banner.setBackground(COLOR_ENCABEZADO);
        banner.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));

        JButton btnVolver = crearBotonVolver(accionVolver);
        banner.add(btnVolver, BorderLayout.WEST);

        JLabel lblTitulo = new JLabel(tituloSeccion);
        lblTitulo.setFont(FUENTE_TITULO);
        lblTitulo.setForeground(Color.WHITE);
        banner.add(lblTitulo, BorderLayout.CENTER);

        if (componenteDerecha != null) {
            banner.add(componenteDerecha, BorderLayout.EAST);
        }
        return banner;
    }

    /**
     * Devuelve el área útil real del monitor principal descontando la barra de tareas del sistema
     * y respetando el escalado DPI activo (ej. 125% o 150% en notebooks Windows de 14").
     */
    public static Rectangle obtenerAreaPantallaUtil() {
        try {
            if (!GraphicsEnvironment.isHeadless()) {
                return GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            }
        } catch (Exception exIgnorado) {
            // Entorno headless o de pruebas
        }
        return new Rectangle(0, 0, 1280, 720);
    }

    /**
     * Ajusta un diálogo o ventana secundaria para que:
     * 1) Nunca sea más chico que el tamaño preferido real de sus campos/controles (usando pack()),
     *    evitando que cajas de texto o botones queden recortados.
     * 2) Nunca supere el área útil de una pantalla de 14" (descontando barra de tareas).
     */
    public static void ajustarDialogoAPantalla(Window dialogo,
                                               Component referenciaCentro,
                                               int anchoIdeal,
                                               int altoIdeal,
                                               int anchoMinimo,
                                               int altoMinimo) {
        Rectangle areaUtil = obtenerAreaPantallaUtil();
        int maxAncho = Math.max(480, areaUtil.width - 32);
        int maxAlto = Math.max(360, areaUtil.height - 32);

        int minW = Math.min(anchoMinimo, maxAncho);
        int minH = Math.min(altoMinimo, maxAlto);
        dialogo.setMinimumSize(new Dimension(minW, minH));

        dialogo.pack();
        Dimension preferido = dialogo.getPreferredSize();

        int anchoFinal = Math.min(maxAncho, Math.max(anchoIdeal, preferido.width));
        int altoFinal = Math.min(maxAlto, Math.max(altoIdeal, preferido.height));

        dialogo.setSize(anchoFinal, altoFinal);
        dialogo.setLocationRelativeTo(referenciaCentro);
    }

    /**
     * Configura una tabla Swing con filas legibles y encabezados claros para notebooks.
     */
    public static void configurarTabla(JTable tabla) {
        tabla.setFont(FUENTE_TABLA);
        tabla.setRowHeight(30);
        tabla.setGridColor(new Color(205, 212, 220));
        tabla.setSelectionBackground(new Color(200, 224, 248));
        tabla.setSelectionForeground(Color.BLACK);

        JTableHeader header = tabla.getTableHeader();
        header.setFont(new Font("SansSerif", Font.BOLD, 14));
        header.setBackground(new Color(222, 230, 240));
        header.setForeground(COLOR_ENCABEZADO);
        header.setPreferredSize(new Dimension(header.getWidth(), 34));
    }
}
