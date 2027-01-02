package almacen.vista;

import almacen.modelo.ConfiguracionNegocio;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Stroke;
import java.awt.Window;
import java.awt.event.ActionListener;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableModel;

/**
 * Clase utilitaria de diseño visual optimizada para pantallas de notebooks de 14" o más,
 * con soporte completo de tema Claro / Oscuro (FlatLaf) y líneas horizontales punteadas
 * en tablas y áreas de texto multilínea.
 */
public class EstiloUI {

    private static volatile boolean temaOscuroActivo = false;

    public static final Color COLOR_FONDO_VENTANA = new Color(242, 245, 250);
    public static final Color COLOR_ENCABEZADO = new Color(21, 47, 84);
    public static final Color COLOR_BOTON_PRIMARIO = new Color(25, 118, 210);
    public static final Color COLOR_BOTON_EXITO = new Color(46, 125, 50);
    public static final Color COLOR_BOTON_PELIGRO = new Color(198, 40, 40);
    public static final Color COLOR_BOTON_ADVERTENCIA = new Color(230, 81, 0);
    public static final Color COLOR_BOTON_MORADO = new Color(106, 27, 154);
    public static final Color COLOR_BOTON_NEUTRO = new Color(69, 90, 100);
    public static final Color COLOR_BOTON_VOLVER = new Color(255, 193, 7);

    // Paleta oscura Slate / Charcoal con alto contraste
    private static final Color DARK_FONDO_VENTANA = new Color(24, 28, 36);
    private static final Color DARK_SUPERFICIE = new Color(34, 40, 50);
    private static final Color DARK_SUPERFICIE_SUAVE = new Color(41, 48, 60);
    private static final Color DARK_SUPERFICIE_EXITO = new Color(27, 54, 38);
    private static final Color DARK_SUPERFICIE_INFO = new Color(26, 46, 68);
    private static final Color DARK_SUPERFICIE_ADVERTENCIA = new Color(66, 50, 24);
    private static final Color DARK_SUPERFICIE_PELIGRO = new Color(74, 30, 34);
    private static final Color DARK_TEXTO_PRINCIPAL = new Color(236, 240, 246);
    private static final Color DARK_TEXTO_SECUNDARIO = new Color(176, 188, 204);
    private static final Color DARK_TEXTO_EXITO = new Color(129, 214, 140);
    private static final Color DARK_TEXTO_INFO = new Color(116, 185, 255);
    private static final Color DARK_TEXTO_PELIGRO = new Color(255, 138, 128);
    private static final Color DARK_TEXTO_ADVERTENCIA = new Color(255, 183, 77);
    private static final Color DARK_TABLA_FONDO = new Color(32, 38, 48);
    private static final Color DARK_TABLA_ALTERNA = new Color(39, 46, 58);
    private static final Color DARK_TABLA_HEADER_FONDO = new Color(46, 55, 70);
    private static final Color DARK_TABLA_HEADER_TEXTO = new Color(228, 236, 246);
    private static final Color DARK_TABLA_SEL_FONDO = new Color(47, 92, 142);
    private static final Color DARK_LINEA_PUNTEADA = new Color(92, 106, 126);

    private static final Color LIGHT_LINEA_PUNTEADA = new Color(170, 182, 198);

    private static final String PROP_BG_ORIG = "estilo.bg.orig";
    private static final String PROP_FG_ORIG = "estilo.fg.orig";

    // Fuentes calibradas para alta legibilidad sin desbordar pantallas de 14 pulgadas
    public static final Font FUENTE_TITULO_MENU = new Font("SansSerif", Font.BOLD, 26);
    public static final Font FUENTE_TITULO = new Font("SansSerif", Font.BOLD, 21);
    public static final Font FUENTE_SUBTITULO = new Font("SansSerif", Font.BOLD, 16);
    public static final Font FUENTE_ETIQUETA = new Font("SansSerif", Font.BOLD, 14);
    public static final Font FUENTE_BOTON_GRANDE = new Font("SansSerif", Font.BOLD, 16);
    public static final Font FUENTE_CAMPO = new Font("SansSerif", Font.PLAIN, 15);
    public static final Font FUENTE_TABLA = new Font("SansSerif", Font.PLAIN, 15);
    public static final Font FUENTE_TOTAL_GIGANTE = new Font("SansSerif", Font.BOLD, 32);

    // =========================================================================
    // PALETA DINÁMICA CONSCIENTE DEL TEMA ACTIVO (CLARO / OSCURO)
    // =========================================================================

    public static boolean esTemaOscuro() {
        return temaOscuroActivo;
    }

    public static Color colorFondoVentana() {
        return temaOscuroActivo ? DARK_FONDO_VENTANA : COLOR_FONDO_VENTANA;
    }

    public static Color colorSuperficie() {
        return temaOscuroActivo ? DARK_SUPERFICIE : Color.WHITE;
    }

    public static Color colorSuperficieSuave() {
        return temaOscuroActivo ? DARK_SUPERFICIE_SUAVE : new Color(246, 249, 252);
    }

    public static Color colorSuperficieExito() {
        return temaOscuroActivo ? DARK_SUPERFICIE_EXITO : new Color(232, 245, 233);
    }

    public static Color colorSuperficieInfo() {
        return temaOscuroActivo ? DARK_SUPERFICIE_INFO : new Color(235, 245, 255);
    }

    public static Color colorSuperficieAdvertencia() {
        return temaOscuroActivo ? DARK_SUPERFICIE_ADVERTENCIA : new Color(255, 246, 226);
    }

    public static Color colorSuperficiePeligro() {
        return temaOscuroActivo ? DARK_SUPERFICIE_PELIGRO : new Color(255, 235, 238);
    }

    public static Color colorTextoPrincipal() {
        return temaOscuroActivo ? DARK_TEXTO_PRINCIPAL : new Color(20, 28, 38);
    }

    public static Color colorTextoSecundario() {
        return temaOscuroActivo ? DARK_TEXTO_SECUNDARIO : new Color(78, 90, 106);
    }

    public static Color colorTextoExito() {
        return temaOscuroActivo ? DARK_TEXTO_EXITO : new Color(27, 94, 32);
    }

    public static Color colorTextoInfo() {
        return temaOscuroActivo ? DARK_TEXTO_INFO : new Color(13, 71, 161);
    }

    public static Color colorTextoPeligro() {
        return temaOscuroActivo ? DARK_TEXTO_PELIGRO : new Color(183, 28, 28);
    }

    public static Color colorTextoAdvertencia() {
        return temaOscuroActivo ? DARK_TEXTO_ADVERTENCIA : new Color(210, 81, 0);
    }

    public static Color colorTablaFondo() {
        return temaOscuroActivo ? DARK_TABLA_FONDO : Color.WHITE;
    }

    public static Color colorTablaFilaAlterna() {
        return temaOscuroActivo ? DARK_TABLA_ALTERNA : new Color(247, 250, 253);
    }

    public static Color colorTablaHeaderFondo() {
        return temaOscuroActivo ? DARK_TABLA_HEADER_FONDO : new Color(222, 230, 240);
    }

    public static Color colorTablaHeaderTexto() {
        return temaOscuroActivo ? DARK_TABLA_HEADER_TEXTO : COLOR_ENCABEZADO;
    }

    public static Color colorTablaSeleccionFondo() {
        return temaOscuroActivo ? DARK_TABLA_SEL_FONDO : new Color(200, 224, 248);
    }

    public static Color colorTablaSeleccionTexto() {
        return temaOscuroActivo ? Color.WHITE : Color.BLACK;
    }

    public static Color colorLineaPunteada() {
        return temaOscuroActivo ? DARK_LINEA_PUNTEADA : LIGHT_LINEA_PUNTEADA;
    }

    // =========================================================================
    // APLICACIÓN DE LOOK & FEEL Y RE-TEMATIZADO COMPLETO DEL ÁRBOL SWING
    // =========================================================================

    /**
     * Aplica FlatLaf (claro u oscuro) con esquinas suavizadas y controles modernos,
     * con fallback seguro al Look & Feel estándar si el JAR no estuviera presente.
     */
    public static void aplicarLookAndFeel(String temaUi) {
        boolean oscuro = ConfiguracionNegocio.TEMA_OSCURO.equalsIgnoreCase(temaUi);
        temaOscuroActivo = oscuro;
        try {
            UIManager.put("Button.arc", 10);
            UIManager.put("Component.arc", 8);
            UIManager.put("TextComponent.arc", 8);
            UIManager.put("ProgressBar.arc", 8);
            UIManager.put("ScrollBar.width", 12);
            String claseLaf = oscuro
                    ? "com.formdev.flatlaf.FlatDarkLaf"
                    : "com.formdev.flatlaf.FlatLightLaf";
            UIManager.setLookAndFeel(claseLaf);
        } catch (Exception exFallback) {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception exIgnorado) {
                // Continuar con Look & Feel por defecto
            }
        }
    }

    public static void refrescarTemaVentanasAbiertas(String temaUi) {
        aplicarLookAndFeel(temaUi);
        for (Window w : Window.getWindows()) {
            SwingUtilities.updateComponentTreeUI(w);
            aplicarTemaEnContenedor(w);
            w.revalidate();
            w.repaint();
        }
    }

    /**
     * Recorre recursivamente un contenedor Swing para adaptar todos los fondos,
     * textos, bordes con título, tablas y áreas multilínea al tema activo
     * (Claro u Oscuro), preservando botones de acción de colores y banners oscuros.
     */
    public static void aplicarTemaEnContenedor(Component comp) {
        if (comp == null) {
            return;
        }
        if (comp instanceof JComponent) {
            JComponent jc = (JComponent) comp;
            boolean esControlAccion = (jc instanceof JButton);
            boolean sobreFondoOscuro = tieneAncestroFondoOscuro(jc);

            if (!esControlAccion) {
                if (jc instanceof JTable) {
                    configurarTabla((JTable) jc);
                } else if (jc instanceof JTextArea) {
                    JTextArea area = (JTextArea) jc;
                    area.setBackground(colorSuperficieSuave());
                    area.setForeground(colorTextoPrincipal());
                    area.setCaretColor(colorTextoPrincipal());
                } else if (jc instanceof JViewport) {
                    jc.setBackground(colorTablaFondo());
                } else if (jc instanceof JScrollPane || jc instanceof JSplitPane || jc instanceof JTabbedPane) {
                    jc.setBackground(colorFondoVentana());
                    if (jc instanceof JTabbedPane) {
                        jc.setForeground(colorTextoPrincipal());
                    }
                } else if (jc instanceof JPanel) {
                    adaptarFondoPanel(jc);
                } else if (jc instanceof JLabel || jc instanceof JCheckBox || jc instanceof JRadioButton) {
                    if (jc.isOpaque()) {
                        adaptarFondoPanel(jc);
                    }
                    if (!sobreFondoOscuro) {
                        adaptarForegroundTexto(jc);
                    }
                }
                adaptarBordeConTitulo(jc.getBorder());
            } else {
                // Botones neutros sin color fuerte (ej. botones estándar o de billetes rápidos)
                adaptarBotonNeutro((AbstractButton) jc);
            }
        }

        if (comp instanceof Container) {
            Component[] hijos = ((Container) comp).getComponents();
            for (int i = 0; i < hijos.length; i++) {
                aplicarTemaEnContenedor(hijos[i]);
            }
        }
    }

    private static void adaptarFondoPanel(JComponent jc) {
        if (!jc.isOpaque() && !(jc instanceof JPanel)) {
            return;
        }
        Color orig = obtenerColorOriginal(jc, PROP_BG_ORIG, jc.getBackground());
        if (orig == null) {
            return;
        }
        // Si el color original era oscuro o saturado (banner, tarjeta de color), conservarlo
        if (esColorOscuroOSaturadoFuerte(orig)) {
            return;
        }
        if (!temaOscuroActivo) {
            jc.setBackground(orig);
            return;
        }
        // Mapear tonos claros originales a su equivalente en paleta oscura
        if (esIgualA(orig, COLOR_FONDO_VENTANA)) {
            jc.setBackground(DARK_FONDO_VENTANA);
        } else if (esIgualA(orig, Color.WHITE)) {
            jc.setBackground(DARK_SUPERFICIE);
        } else if (orig.getGreen() > orig.getRed() + 8 && orig.getGreen() > orig.getBlue() + 5) {
            jc.setBackground(DARK_SUPERFICIE_EXITO);
        } else if (orig.getRed() > orig.getBlue() + 18 && orig.getGreen() > orig.getBlue() + 10) {
            jc.setBackground(DARK_SUPERFICIE_ADVERTENCIA);
        } else if (orig.getRed() > orig.getGreen() + 12 && orig.getRed() > orig.getBlue() + 10) {
            jc.setBackground(DARK_SUPERFICIE_PELIGRO);
        } else if (orig.getBlue() > orig.getRed() + 8) {
            jc.setBackground(DARK_SUPERFICIE_INFO);
        } else {
            jc.setBackground(DARK_SUPERFICIE_SUAVE);
        }
    }

    private static void adaptarForegroundTexto(JComponent jc) {
        Color orig = obtenerColorOriginal(jc, PROP_FG_ORIG, jc.getForeground());
        if (orig == null) {
            return;
        }
        if (!temaOscuroActivo) {
            jc.setForeground(orig);
            return;
        }
        int brillo = calcularBrillo(orig);
        if (brillo >= 175) {
            // Ya es claro
            return;
        }
        if (orig.getGreen() > orig.getRed() + 25 && orig.getGreen() > orig.getBlue() + 20) {
            jc.setForeground(DARK_TEXTO_EXITO);
        } else if (orig.getBlue() > orig.getRed() + 30) {
            jc.setForeground(DARK_TEXTO_INFO);
        } else if (orig.getRed() > orig.getGreen() + 50 && orig.getGreen() < 60) {
            jc.setForeground(DARK_TEXTO_PELIGRO);
        } else if (orig.getRed() > orig.getBlue() + 60 && orig.getGreen() >= 60) {
            jc.setForeground(DARK_TEXTO_ADVERTENCIA);
        } else if (brillo >= 75) {
            jc.setForeground(DARK_TEXTO_SECUNDARIO);
        } else {
            jc.setForeground(DARK_TEXTO_PRINCIPAL);
        }
    }

    private static void adaptarBotonNeutro(AbstractButton btn) {
        Color origBg = obtenerColorOriginal(btn, PROP_BG_ORIG, btn.getBackground());
        Color origFg = obtenerColorOriginal(btn, PROP_FG_ORIG, btn.getForeground());
        if (origBg == null) {
            return;
        }
        // Conservar botones de acción de color (Verde, Azul, Rojo, Morado, Naranja, Amarillo Volver)
        if (esColorOscuroOSaturadoFuerte(origBg) || esIgualA(origBg, COLOR_BOTON_VOLVER)) {
            return;
        }
        if (temaOscuroActivo) {
            btn.setBackground(DARK_SUPERFICIE_SUAVE);
            btn.setForeground(DARK_TEXTO_PRINCIPAL);
        } else {
            btn.setBackground(origBg);
            if (origFg != null) {
                btn.setForeground(origFg);
            }
        }
    }

    private static void adaptarBordeConTitulo(Border border) {
        if (border == null) {
            return;
        }
        if (border instanceof TitledBorder) {
            TitledBorder tb = (TitledBorder) border;
            tb.setTitleColor(colorTextoPrincipal());
            adaptarBordeConTitulo(tb.getBorder());
        } else if (border instanceof CompoundBorder) {
            CompoundBorder cb = (CompoundBorder) border;
            adaptarBordeConTitulo(cb.getOutsideBorder());
            adaptarBordeConTitulo(cb.getInsideBorder());
        }
    }

    private static Color obtenerColorOriginal(JComponent jc, String clave, Color actual) {
        Object guardado = jc.getClientProperty(clave);
        if (guardado instanceof Color) {
            return (Color) guardado;
        }
        if (actual != null) {
            jc.putClientProperty(clave, actual);
        }
        return actual;
    }

    private static boolean tieneAncestroFondoOscuro(Component c) {
        Component p = c.getParent();
        while (p != null) {
            if (p instanceof JComponent && p.isOpaque()) {
                Color bg = p.getBackground();
                if (bg != null && calcularBrillo(bg) < 115 && esColorOscuroOSaturadoFuerte(bg)) {
                    return true;
                }
                // Si el ancestro opaco es una superficie clara o de paleta oscura estándar, detener
                return false;
            }
            p = p.getParent();
        }
        return false;
    }

    private static boolean esColorOscuroOSaturadoFuerte(Color c) {
        int brillo = calcularBrillo(c);
        int max = Math.max(c.getRed(), Math.max(c.getGreen(), c.getBlue()));
        int min = Math.min(c.getRed(), Math.min(c.getGreen(), c.getBlue()));
        int saturacion = max - min;
        return brillo < 165 || saturacion > 85;
    }

    private static int calcularBrillo(Color c) {
        return (int) (0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue());
    }

    private static boolean esIgualA(Color a, Color b) {
        return a != null && b != null
                && a.getRed() == b.getRed()
                && a.getGreen() == b.getGreen()
                && a.getBlue() == b.getBlue();
    }

    // =========================================================================
    // COMPONENTES CON LÍNEAS HORIZONTALES PUNTEADAS (TABLAS Y ÁREAS MULTILÍNEA)
    // =========================================================================

    /**
     * Crea una {@link JTable} con líneas horizontales punteadas entre filas para
     * facilitar la lectura visual de principio a fin de cada renglón.
     */
    public static JTable crearTabla(TableModel modelo) {
        return new TablaConLineasPunteadas(modelo);
    }

    /**
     * Crea un {@link JTextArea} multilínea con líneas horizontales punteadas entre
     * filas de texto para guiar visualmente dónde empieza y termina cada renglón.
     */
    public static JTextArea crearAreaTextoPunteado(String texto, int filas, int columnas) {
        AreaTextoConLineasPunteadas area = new AreaTextoConLineasPunteadas(texto, filas, columnas);
        area.setBackground(colorSuperficieSuave());
        area.setForeground(colorTextoPrincipal());
        area.setCaretColor(colorTextoPrincipal());
        return area;
    }

    public static JTextArea crearAreaTextoPunteado() {
        return crearAreaTextoPunteado("", 0, 0);
    }

    /**
     * Subclase de {@link JTable} que dibuja líneas horizontales punteadas sutiles
     * al final de cada fila, compatible con cualquier renderer personalizado y tema.
     */
    public static class TablaConLineasPunteadas extends JTable {

        private static final Stroke STROKE_PUNTEADO = new BasicStroke(
                1.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[] { 4.0f, 3.0f }, 0.0f);

        public TablaConLineasPunteadas(TableModel modelo) {
            super(modelo);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setColor(colorLineaPunteada());
                g2.setStroke(STROKE_PUNTEADO);
                int ancho = getWidth();
                int rowCount = getRowCount();
                for (int r = 0; r < rowCount; r++) {
                    Rectangle rect = getCellRect(r, 0, true);
                    int y = rect.y + rect.height - 1;
                    g2.drawLine(0, y, ancho, y);
                }
            } finally {
                g2.dispose();
            }
        }
    }

    /**
     * Subclase de {@link JTextArea} que dibuja líneas horizontales punteadas
     * entre cada renglón de texto para mejorar la legibilidad de comprobantes y resúmenes.
     */
    public static class AreaTextoConLineasPunteadas extends JTextArea {

        private static final Stroke STROKE_PUNTEADO = new BasicStroke(
                1.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[] { 4.0f, 4.0f }, 0.0f);

        public AreaTextoConLineasPunteadas(String text, int rows, int columns) {
            super(text, rows, columns);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            FontMetrics fm = getFontMetrics(getFont());
            int altoLinea = fm.getHeight();
            if (altoLinea <= 0) {
                return;
            }
            Insets ins = getInsets();
            int ancho = getWidth() - ins.right;
            int altoTotal = getHeight() - ins.bottom;

            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setColor(colorLineaPunteada());
                g2.setStroke(STROKE_PUNTEADO);
                int y = ins.top + altoLinea - 1;
                while (y < altoTotal) {
                    g2.drawLine(ins.left, y, ancho, y);
                    y += altoLinea;
                }
            } finally {
                g2.dispose();
            }
        }
    }

    // =========================================================================
    // BOTONES, BANNERS Y CONFIGURACIÓN DE TABLAS / DIÁLOGOS
    // =========================================================================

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

    public static void ajustarDialogoAPantalla(Window dialogo,
                                               Component referenciaCentro,
                                               int anchoIdeal,
                                               int altoIdeal,
                                               int anchoMinimo,
                                               int altoMinimo) {
        aplicarTemaEnContenedor(dialogo);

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
     * Configura una tabla Swing con filas legibles, líneas horizontales punteadas
     * (desactivando el grid horizontal sólido) y colores adaptados al tema activo.
     */
    public static void configurarTabla(JTable tabla) {
        tabla.setFont(FUENTE_TABLA);
        tabla.setRowHeight(30);
        tabla.setBackground(colorTablaFondo());
        tabla.setForeground(colorTextoPrincipal());
        tabla.setShowHorizontalLines(false);
        tabla.setShowVerticalLines(true);
        tabla.setGridColor(colorLineaPunteada());
        tabla.setSelectionBackground(colorTablaSeleccionFondo());
        tabla.setSelectionForeground(colorTablaSeleccionTexto());

        JTableHeader header = tabla.getTableHeader();
        header.setFont(new Font("SansSerif", Font.BOLD, 14));
        header.setBackground(colorTablaHeaderFondo());
        header.setForeground(colorTablaHeaderTexto());
        header.setPreferredSize(new Dimension(header.getWidth(), 34));
    }
}
