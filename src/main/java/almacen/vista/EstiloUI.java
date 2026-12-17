package almacen.vista;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.JTableHeader;

/**
 * Clase utilitaria de diseño visual con escalado tipográfico aumentado,
 * optimizado específicamente para pantallas de notebooks (alta legibilidad en
 * títulos de botones, encabezados de secciones, campos de entrada y tablas).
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

    // Fuentes escaladas para óptima visibilidad en pantallas de notebooks
    public static final Font FUENTE_TITULO_MENU = new Font("SansSerif", Font.BOLD, 28);
    public static final Font FUENTE_TITULO = new Font("SansSerif", Font.BOLD, 24);
    public static final Font FUENTE_SUBTITULO = new Font("SansSerif", Font.BOLD, 17);
    public static final Font FUENTE_ETIQUETA = new Font("SansSerif", Font.BOLD, 15);
    public static final Font FUENTE_BOTON_GRANDE = new Font("SansSerif", Font.BOLD, 17);
    public static final Font FUENTE_CAMPO = new Font("SansSerif", Font.PLAIN, 16);
    public static final Font FUENTE_TABLA = new Font("SansSerif", Font.PLAIN, 15);
    public static final Font FUENTE_TOTAL_GIGANTE = new Font("SansSerif", Font.BOLD, 38);

    /**
     * Crea un botón grande con título destacado (14pt) y subtítulo descriptivo (10.5pt)
     * optimizado para pantallas de notebooks.
     */
    public static JButton crearBotonGrande(String tituloPrincipal, String descripcionAccion, Color colorFondo) {
        String html = "<html><center><b style='font-size:16pt;'>" + tituloPrincipal + "</b><br>"
                    + "<span style='font-size:12pt; font-weight:normal;'>" + descripcionAccion + "</span></center></html>";
        JButton boton = new JButton(html);
        boton.setBackground(colorFondo);
        boton.setForeground(Color.WHITE);
        boton.setFocusPainted(false);
        boton.setOpaque(true);
        boton.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(colorFondo.darker(), 2),
                BorderFactory.createEmptyBorder(10, 16, 10, 16)
        ));
        boton.setPreferredSize(new Dimension(235, 74));
        boton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return boton;
    }

    /**
     * Crea el botón estándar de retroceso ("⬅ VOLVER ATRÁS") para las vistas secundarias
     * dentro del esquema de navegación de ventana única (CardLayout).
     */
    public static JButton crearBotonVolver(ActionListener accionVolver) {
        JButton btnVolver = new JButton("⬅ VOLVER ATRÁS");
        btnVolver.setFont(new Font("SansSerif", Font.BOLD, 18));
        btnVolver.setBackground(COLOR_BOTON_VOLVER);
        btnVolver.setForeground(new Color(20, 20, 20));
        btnVolver.setFocusPainted(false);
        btnVolver.setOpaque(true);
        btnVolver.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(215, 155, 0), 2),
                BorderFactory.createEmptyBorder(8, 18, 8, 18)
        ));
        btnVolver.setCursor(new Cursor(Cursor.HAND_CURSOR));
        if (accionVolver != null) {
            btnVolver.addActionListener(accionVolver);
        }
        return btnVolver;
    }

    /**
     * Construye una barra de encabezado de sección con botón "Volver atrás" integrado a la izquierda,
     * título de sección escalado en el centro y un componente opcional a la derecha.
     */
    public static JPanel crearBarraEncabezadoSeccion(String tituloSeccion,
                                                     ActionListener accionVolver,
                                                     JComponent componenteDerecha) {
        JPanel banner = new JPanel(new BorderLayout(16, 8));
        banner.setBackground(COLOR_ENCABEZADO);
        banner.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));

        JPanel panelIzq = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        panelIzq.setOpaque(false);
        JButton btnVolver = crearBotonVolver(accionVolver);
        JLabel lblTitulo = new JLabel(tituloSeccion);
        lblTitulo.setFont(FUENTE_TITULO);
        lblTitulo.setForeground(Color.WHITE);

        panelIzq.add(btnVolver);
        panelIzq.add(lblTitulo);
        banner.add(panelIzq, BorderLayout.WEST);

        if (componenteDerecha != null) {
            banner.add(componenteDerecha, BorderLayout.EAST);
        }
        return banner;
    }

    /**
     * Configura una tabla Swing con filas amplias y encabezados escalados para notebooks.
     */
    public static void configurarTabla(JTable tabla) {
        tabla.setFont(FUENTE_TABLA);
        tabla.setRowHeight(32);
        tabla.setGridColor(new Color(205, 212, 220));
        tabla.setSelectionBackground(new Color(200, 224, 248));
        tabla.setSelectionForeground(Color.BLACK);

        JTableHeader header = tabla.getTableHeader();
        header.setFont(new Font("SansSerif", Font.BOLD, 15));
        header.setBackground(new Color(222, 230, 240));
        header.setForeground(COLOR_ENCABEZADO);
        header.setPreferredSize(new Dimension(header.getWidth(), 38));
    }
}
