package almacen.vista;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * Ventana Única Principal del Sistema de Gestión de Almacén y Punto de Venta (POS) v3.0.
 * Implementa navegación en ventana única (CardLayout) e integra:
 * - Venta de productos pesables por monto en pesos ($) con inferencia matemática de Kilos/Gramos.
 * - Cobros con QR Atendido de Mercado Pago (Instore Orders + Polling asíncrono con SwingWorker).
 * - Transacciones SQL atómicas (Commit/Rollback) para tickets y descuento fraccionario de inventario.
 */
public class VentanaMenuPrincipal extends JFrame {

    public static final String VISTA_MENU = "MENU";
    public static final String VISTA_NUEVA_VENTA = "VENTA";
    public static final String VISTA_CUENTAS_CORRIENTES = "CUENTAS_CORRIENTES";
    public static final String VISTA_GESTION_PRODUCTOS = "PRODUCTOS";
    public static final String VISTA_CARGA_STOCK = "STOCK";
    public static final String VISTA_METRICAS = "METRICAS";

    private final ControladorAlmacen controlador;
    private CardLayout cardLayout;
    private JPanel panelContenedorCards;
    private final List<String> historialVistas;
    private String vistaActual;

    private VentanaNuevaVenta panelNuevaVenta;
    private VentanaCuentasCorrientes panelCuentasCorrientes;
    private VentanaGestionProductos panelGestionProductos;
    private VentanaCargaStock panelCargaStock;
    private VentanaMetricasNegocio panelMetricasNegocio;

    public VentanaMenuPrincipal(ControladorAlmacen controlador) {
        this.controlador = controlador;
        this.historialVistas = new ArrayList<>();
        this.vistaActual = VISTA_MENU;

        configurarVentana();
        inicializarCardLayoutYVistas();
    }

    private void configurarVentana() {
        setTitle("Sistema Almacen v4");
        setSize(1280, 780);
        setMinimumSize(new Dimension(1024, 680));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout());

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                ConexionBD.cerrarConexion();
            }

            @Override
            public void windowActivated(WindowEvent e) {
                if (VISTA_NUEVA_VENTA.equals(vistaActual) && panelNuevaVenta != null) {
                    panelNuevaVenta.enfocarCampoCodigoBarras();
                }
            }
        });
    }

    private void inicializarCardLayoutYVistas() {
        cardLayout = new CardLayout();
        panelContenedorCards = new JPanel(cardLayout);
        panelContenedorCards.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JPanel panelMenu = construirPanelMenuPrincipal();

        panelNuevaVenta = new VentanaNuevaVenta(controlador, this);
        panelCuentasCorrientes = new VentanaCuentasCorrientes(controlador, this);
        panelGestionProductos = new VentanaGestionProductos(controlador, this);
        panelCargaStock = new VentanaCargaStock(controlador, this);
        panelMetricasNegocio = new VentanaMetricasNegocio(controlador, this);

        panelContenedorCards.add(panelMenu, VISTA_MENU);
        panelContenedorCards.add(panelNuevaVenta, VISTA_NUEVA_VENTA);
        panelContenedorCards.add(panelCuentasCorrientes, VISTA_CUENTAS_CORRIENTES);
        panelContenedorCards.add(panelGestionProductos, VISTA_GESTION_PRODUCTOS);
        panelContenedorCards.add(panelCargaStock, VISTA_CARGA_STOCK);
        panelContenedorCards.add(panelMetricasNegocio, VISTA_METRICAS);

        add(panelContenedorCards, BorderLayout.CENTER);
        cardLayout.show(panelContenedorCards, VISTA_MENU);
    }

    private JPanel construirPanelMenuPrincipal() {
        JPanel panelMenu = new JPanel(new BorderLayout(18, 18));
        panelMenu.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JPanel panelEncabezado = new JPanel(new BorderLayout(8, 8));
        panelEncabezado.setBackground(EstiloUI.COLOR_ENCABEZADO);
        panelEncabezado.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));

        JLabel lblTitulo = new JLabel("SISTEMA DE GESTIÓN Y PUNTO DE VENTA", SwingConstants.CENTER);
        lblTitulo.setFont(EstiloUI.FUENTE_TITULO_MENU);
        lblTitulo.setForeground(Color.WHITE);

        JLabel lblSubtitulo = new JLabel(
                "Despensa Saya",
                SwingConstants.CENTER);
        lblSubtitulo.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblSubtitulo.setForeground(new Color(207, 226, 243));

        panelEncabezado.add(lblTitulo, BorderLayout.NORTH);
        panelEncabezado.add(lblSubtitulo, BorderLayout.SOUTH);
        panelMenu.add(panelEncabezado, BorderLayout.NORTH);

        JPanel panelCentral = new JPanel(new GridLayout(3, 2, 24, 24));
        panelCentral.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelCentral.setBorder(BorderFactory.createEmptyBorder(12, 36, 12, 36));

        JButton btnNuevaVenta = EstiloUI.crearBotonGrande(
                "1. EMPEZAR NUEVA VENTA (CAJA / POS / QR)",
                "Escanear unidades, calcular pesables por monto ($) y cobrar con QR Mercado Pago o Fiado",
                EstiloUI.COLOR_BOTON_EXITO);

        JButton btnCuentasCorrientes = EstiloUI.crearBotonGrande(
                "2. FIADOS (DEUDORES)",
                "Ver deuda acumulada por cliente, tickets pendientes y registrar pagos parciales",
                EstiloUI.COLOR_BOTON_MORADO);

        JButton btnGestionProductos = EstiloUI.crearBotonGrande(
                "3. SUBIR Y GESTIONAR PRODUCTOS",
                "Registrar catálogo con código de barras, rubro (pesables $/Kg o unidades) y stock",
                EstiloUI.COLOR_BOTON_PRIMARIO);

        JButton btnCargaStock = EstiloUI.crearBotonGrande(
                "4. CARGAR STOCK (MANUAL O PLANILLA EXCEL)",
                "Sumar unidades o kilos manualmente o importando un archivo Excel (.xlsx / .csv)",
                EstiloUI.COLOR_BOTON_ADVERTENCIA);

        JButton btnMetricas = EstiloUI.crearBotonGrande(
                "5. MÉTRICAS Y REPORTES DE NEGOCIO",
                "Recaudación diaria, semanal y mensual, fiado por cobrar y productos menos vendidos",
                EstiloUI.COLOR_BOTON_NEUTRO);

        JButton btnSalir = EstiloUI.crearBotonGrande(
                "6. CERRAR SISTEMA DE FORMA SEGURA",
                "Guarda los cambios en la base de datos SQL y cierra la aplicación",
                EstiloUI.COLOR_BOTON_PELIGRO);

        panelCentral.add(btnNuevaVenta);
        panelCentral.add(btnCuentasCorrientes);
        panelCentral.add(btnGestionProductos);
        panelCentral.add(btnCargaStock);
        panelCentral.add(btnMetricas);
        panelCentral.add(btnSalir);

        panelMenu.add(panelCentral, BorderLayout.CENTER);

        JPanel panelPie = new JPanel(new BorderLayout());
        panelPie.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelPie.setBorder(BorderFactory.createEmptyBorder(4, 36, 16, 36));
        JLabel lblPie = new JLabel(
                "francocortes2002@gmail.com/2984664449");
        lblPie.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblPie.setForeground(Color.DARK_GRAY);
        panelPie.add(lblPie, BorderLayout.WEST);
        panelMenu.add(panelPie, BorderLayout.SOUTH);

        btnNuevaVenta.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                mostrarVista(VISTA_NUEVA_VENTA);
            }
        });

        btnCuentasCorrientes.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                mostrarVista(VISTA_CUENTAS_CORRIENTES);
            }
        });

        btnGestionProductos.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                mostrarVista(VISTA_GESTION_PRODUCTOS);
            }
        });

        btnCargaStock.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                mostrarVista(VISTA_CARGA_STOCK);
            }
        });

        btnMetricas.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                mostrarVista(VISTA_METRICAS);
            }
        });

        btnSalir.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                int confirmar = JOptionPane.showConfirmDialog(
                        VentanaMenuPrincipal.this,
                        "¿Desea cerrar el Sistema de Gestión de Almacén?",
                        "Confirmar Salida",
                        JOptionPane.YES_NO_OPTION);
                if (confirmar == JOptionPane.YES_OPTION) {
                    ConexionBD.cerrarConexion();
                    dispose();
                    System.exit(0);
                }
            }
        });

        return panelMenu;
    }

    public void mostrarVista(String nombreVistaDestino) {
        if (nombreVistaDestino == null || nombreVistaDestino.equals(vistaActual)) {
            return;
        }
        historialVistas.add(vistaActual);
        activarYRefrescarVista(nombreVistaDestino);
    }

    public void volverAtras() {
        String destino = VISTA_MENU;
        if (!historialVistas.isEmpty()) {
            destino = historialVistas.remove(historialVistas.size() - 1);
        }
        activarYRefrescarVista(destino);
    }

    private void activarYRefrescarVista(String nombreVista) {
        this.vistaActual = nombreVista;
        cardLayout.show(panelContenedorCards, nombreVista);
        if (VISTA_NUEVA_VENTA.equals(nombreVista)) {
            panelNuevaVenta.alMostrarPanel();
        } else if (VISTA_CUENTAS_CORRIENTES.equals(nombreVista)) {
            panelCuentasCorrientes.alMostrarPanel();
        } else if (VISTA_GESTION_PRODUCTOS.equals(nombreVista)) {
            panelGestionProductos.alMostrarPanel();
        } else if (VISTA_CARGA_STOCK.equals(nombreVista)) {
            panelCargaStock.alMostrarPanel();
        } else if (VISTA_METRICAS.equals(nombreVista)) {
            panelMetricasNegocio.alMostrarPanel();
        }
    }
}
