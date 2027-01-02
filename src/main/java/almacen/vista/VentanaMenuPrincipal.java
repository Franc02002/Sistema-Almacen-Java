package almacen.vista;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.modelo.CajaTurno;
import almacen.modelo.ConfiguracionNegocio;
import almacen.modelo.Usuario;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Rectangle;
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
 * Ventana Única Principal del Sistema de Gestión de Almacén y Punto de Venta (POS) v1.0.
 * Incluye control de acceso por roles (ADMIN / CAJERO), indicador de estado de caja en vivo
 * y navegación por CardLayout entre todas las secciones operativas y administrativas.
 */
public class VentanaMenuPrincipal extends JFrame {

    public static final String VISTA_MENU = "MENU";
    public static final String VISTA_NUEVA_VENTA = "VENTA";
    public static final String VISTA_CAJA = "CAJA";
    public static final String VISTA_CUENTAS_CORRIENTES = "CUENTAS_CORRIENTES";
    public static final String VISTA_GESTION_PRODUCTOS = "PRODUCTOS";
    public static final String VISTA_CARGA_STOCK = "STOCK";
    public static final String VISTA_METRICAS = "METRICAS";
    public static final String VISTA_CONFIGURACION = "CONFIGURACION";
    public static final String VISTA_USUARIOS = "USUARIOS";

    private final ControladorAlmacen controlador;
    private CardLayout cardLayout;
    private JPanel panelContenedorCards;
    private final List<String> historialVistas;
    private String vistaActual;

    private JLabel lblSubtituloNegocio;
    private JLabel lblPieSoporte;
    private JLabel lblUsuarioEstado;
    private JLabel lblEstadoCajaMenu;

    private JButton btnGestionProductos;
    private JButton btnCargaStock;
    private JButton btnMetricas;
    private JButton btnConfiguracion;
    private JButton btnUsuarios;

    private VentanaNuevaVenta panelNuevaVenta;
    private VentanaCajaArqueo panelCajaArqueo;
    private VentanaCuentasCorrientes panelCuentasCorrientes;
    private VentanaGestionProductos panelGestionProductos;
    private VentanaCargaStock panelCargaStock;
    private VentanaMetricasNegocio panelMetricasNegocio;
    private VentanaConfiguracion panelConfiguracion;
    private VentanaGestionUsuarios panelGestionUsuarios;

    public VentanaMenuPrincipal(ControladorAlmacen controlador) {
        this.controlador = controlador;
        this.historialVistas = new ArrayList<>();
        this.vistaActual = VISTA_MENU;

        configurarVentana();
        inicializarCardLayoutYVistas();
        actualizarEncabezadoYEstado();
        EstiloUI.aplicarTemaEnContenedor(this);
    }

    private void configurarVentana() {
        setTitle("Sistema POS de Almacén v1.0");

        Rectangle areaUtil = EstiloUI.obtenerAreaPantallaUtil();
        int minAncho = Math.min(980, Math.max(820, areaUtil.width - 40));
        int minAlto = Math.min(600, Math.max(520, areaUtil.height - 40));
        setMinimumSize(new Dimension(minAncho, minAlto));

        int anchoInicial = Math.min(1260, Math.max(minAncho, areaUtil.width - 20));
        int altoInicial = Math.min(720, Math.max(minAlto, areaUtil.height - 20));
        setSize(anchoInicial, altoInicial);
        setLocationRelativeTo(null);

        if (areaUtil.width <= 1550 || areaUtil.height <= 840) {
            setExtendedState(JFrame.MAXIMIZED_BOTH);
        }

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
        panelCajaArqueo = new VentanaCajaArqueo(controlador, this);
        panelCuentasCorrientes = new VentanaCuentasCorrientes(controlador, this);
        panelGestionProductos = new VentanaGestionProductos(controlador, this);
        panelCargaStock = new VentanaCargaStock(controlador, this);
        panelMetricasNegocio = new VentanaMetricasNegocio(controlador, this);
        panelConfiguracion = new VentanaConfiguracion(controlador, this);
        panelGestionUsuarios = new VentanaGestionUsuarios(controlador, this);

        panelContenedorCards.add(panelMenu, VISTA_MENU);
        panelContenedorCards.add(panelNuevaVenta, VISTA_NUEVA_VENTA);
        panelContenedorCards.add(panelCajaArqueo, VISTA_CAJA);
        panelContenedorCards.add(panelCuentasCorrientes, VISTA_CUENTAS_CORRIENTES);
        panelContenedorCards.add(panelGestionProductos, VISTA_GESTION_PRODUCTOS);
        panelContenedorCards.add(panelCargaStock, VISTA_CARGA_STOCK);
        panelContenedorCards.add(panelMetricasNegocio, VISTA_METRICAS);
        panelContenedorCards.add(panelConfiguracion, VISTA_CONFIGURACION);
        panelContenedorCards.add(panelGestionUsuarios, VISTA_USUARIOS);

        add(panelContenedorCards, BorderLayout.CENTER);
        cardLayout.show(panelContenedorCards, VISTA_MENU);
    }

    private JPanel construirPanelMenuPrincipal() {
        JPanel panelMenu = new JPanel(new BorderLayout(12, 12));
        panelMenu.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JPanel panelEncabezado = new JPanel(new BorderLayout(6, 6));
        panelEncabezado.setBackground(EstiloUI.COLOR_ENCABEZADO);
        panelEncabezado.setBorder(BorderFactory.createEmptyBorder(14, 22, 14, 22));

        JPanel panelTitulos = new JPanel(new GridLayout(2, 1, 2, 2));
        panelTitulos.setOpaque(false);

        JLabel lblTitulo = new JLabel("SISTEMA DE GESTIÓN Y PUNTO DE VENTA", SwingConstants.LEFT);
        lblTitulo.setFont(EstiloUI.FUENTE_TITULO_MENU);
        lblTitulo.setForeground(Color.WHITE);

        lblSubtituloNegocio = new JLabel("", SwingConstants.LEFT);
        lblSubtituloNegocio.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblSubtituloNegocio.setForeground(new Color(207, 226, 243));

        panelTitulos.add(lblTitulo);
        panelTitulos.add(lblSubtituloNegocio);

        JPanel panelSesion = new JPanel(new GridLayout(2, 1, 2, 4));
        panelSesion.setOpaque(false);

        lblUsuarioEstado = new JLabel("", SwingConstants.RIGHT);
        lblUsuarioEstado.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblUsuarioEstado.setForeground(Color.WHITE);

        JPanel panelCajaYCambio = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        panelCajaYCambio.setOpaque(false);

        lblEstadoCajaMenu = new JLabel("");
        lblEstadoCajaMenu.setFont(new Font("SansSerif", Font.BOLD, 13));

        JButton btnCambiarUsuario = new JButton("Cambiar Usuario");
        btnCambiarUsuario.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnCambiarUsuario.setBackground(EstiloUI.COLOR_BOTON_VOLVER);
        btnCambiarUsuario.setForeground(new Color(20, 20, 20));
        btnCambiarUsuario.setFocusPainted(false);
        btnCambiarUsuario.addActionListener(e -> cambiarUsuarioSesion());

        panelCajaYCambio.add(lblEstadoCajaMenu);
        panelCajaYCambio.add(btnCambiarUsuario);

        panelSesion.add(lblUsuarioEstado);
        panelSesion.add(panelCajaYCambio);

        panelEncabezado.add(panelTitulos, BorderLayout.CENTER);
        panelEncabezado.add(panelSesion, BorderLayout.EAST);
        panelMenu.add(panelEncabezado, BorderLayout.NORTH);

        JPanel panelCentral = new JPanel(new GridLayout(3, 3, 14, 14));
        panelCentral.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelCentral.setBorder(BorderFactory.createEmptyBorder(6, 22, 6, 22));

        JButton btnNuevaVenta = EstiloUI.crearBotonTarjetaMenu(
                "1. NUEVA VENTA (POS / QR / MIXTO)",
                "Escáner, pesables, vuelto, pago mixto, QR MP, tickets e impresión",
                EstiloUI.COLOR_BOTON_EXITO);

        JButton btnCaja = EstiloUI.crearBotonTarjetaMenu(
                "2. CAJA Y ARQUEO DE TURNO",
                "Abrir/cerrar caja, ingresos, retiros y control de efectivo",
                new Color(0, 121, 107));

        JButton btnCuentasCorrientes = EstiloUI.crearBotonTarjetaMenu(
                "3. FIADOS (DEUDORES)",
                "Saldo por cliente, tickets pendientes, pagos parciales y recibos",
                EstiloUI.COLOR_BOTON_MORADO);

        btnGestionProductos = EstiloUI.crearBotonTarjetaMenu(
                "4. PRODUCTOS Y PRECIOS [ADMIN / ENCARGADO]",
                "Catálogo, pesables $/Kg, precios masivos y baja de productos",
                EstiloUI.COLOR_BOTON_PRIMARIO);

        btnCargaStock = EstiloUI.crearBotonTarjetaMenu(
                "5. CARGAR STOCK [ADMIN / ENCARGADO]",
                "Ingreso manual o importación masiva desde Excel / CSV",
                EstiloUI.COLOR_BOTON_ADVERTENCIA);

        btnMetricas = EstiloUI.crearBotonTarjetaMenu(
                "6. MÉTRICAS DE NEGOCIO [ADMIN]",
                "Recaudación, fiados por cobrar y rotación de productos",
                EstiloUI.COLOR_BOTON_NEUTRO);

        btnConfiguracion = EstiloUI.crearBotonTarjetaMenu(
                "7. CONFIGURACIÓN [ADMIN]",
                "Datos del local, promociones, Mercado Pago, tema y backups",
                new Color(57, 73, 171));

        btnUsuarios = EstiloUI.crearBotonTarjetaMenu(
                "8. USUARIOS Y ROLES [ADMIN]",
                "Administrar cajeros, administradores y contraseñas",
                new Color(93, 64, 55));

        JButton btnSalir = EstiloUI.crearBotonTarjetaMenu(
                "9. CERRAR SISTEMA",
                "Respalda la base de datos SQL y cierra de forma segura",
                EstiloUI.COLOR_BOTON_PELIGRO);

        panelCentral.add(btnNuevaVenta);
        panelCentral.add(btnCaja);
        panelCentral.add(btnCuentasCorrientes);
        panelCentral.add(btnGestionProductos);
        panelCentral.add(btnCargaStock);
        panelCentral.add(btnMetricas);
        panelCentral.add(btnConfiguracion);
        panelCentral.add(btnUsuarios);
        panelCentral.add(btnSalir);

        panelMenu.add(panelCentral, BorderLayout.CENTER);

        JPanel panelPie = new JPanel(new BorderLayout());
        panelPie.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelPie.setBorder(BorderFactory.createEmptyBorder(2, 22, 10, 22));
        lblPieSoporte = new JLabel("");
        lblPieSoporte.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblPieSoporte.setForeground(Color.DARK_GRAY);
        panelPie.add(lblPieSoporte, BorderLayout.WEST);
        panelMenu.add(panelPie, BorderLayout.SOUTH);

        btnNuevaVenta.addActionListener(e -> mostrarVista(VISTA_NUEVA_VENTA));
        btnCaja.addActionListener(e -> mostrarVista(VISTA_CAJA));
        btnCuentasCorrientes.addActionListener(e -> mostrarVista(VISTA_CUENTAS_CORRIENTES));
        btnGestionProductos.addActionListener(e -> mostrarVistaAdminOEncargado(VISTA_GESTION_PRODUCTOS));
        btnCargaStock.addActionListener(e -> mostrarVistaAdminOEncargado(VISTA_CARGA_STOCK));
        btnMetricas.addActionListener(e -> mostrarVistaSoloAdmin(VISTA_METRICAS));
        btnConfiguracion.addActionListener(e -> mostrarVistaSoloAdmin(VISTA_CONFIGURACION));
        btnUsuarios.addActionListener(e -> mostrarVistaSoloAdmin(VISTA_USUARIOS));

        btnSalir.addActionListener(e -> {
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
        });

        return panelMenu;
    }

    public void actualizarEncabezadoYEstado() {
        ConfiguracionNegocio cfg = controlador.getConfiguracionNegocio();
        setTitle("Sistema POS de Almacén v1.0 — " + cfg.getNombreNegocio());
        lblSubtituloNegocio.setText(cfg.getNombreNegocio());
        lblPieSoporte.setText(cfg.getContactoSoporte());

        Usuario u = controlador.getUsuarioActual();
        boolean esAdmin = controlador.esAdminActual();
        boolean puedeProductos = controlador.puedeGestionarProductosActual();
        if (u != null) {
            lblUsuarioEstado.setText("Operador: " + u.getNombreCompleto() + " [" + u.getRol() + "]");
        } else {
            lblUsuarioEstado.setText("Sin sesión activa");
        }

        CajaTurno turno = controlador.obtenerTurnoCajaAbierto();
        if (turno != null) {
            lblEstadoCajaMenu.setText("● CAJA ABIERTA (Turno #" + turno.getIdTurno() + ")");
            lblEstadoCajaMenu.setForeground(new Color(165, 214, 167));
        } else {
            lblEstadoCajaMenu.setText("● CAJA CERRADA");
            lblEstadoCajaMenu.setForeground(new Color(255, 205, 210));
        }

        btnGestionProductos.setEnabled(puedeProductos);
        btnCargaStock.setEnabled(puedeProductos);
        btnMetricas.setEnabled(esAdmin);
        btnConfiguracion.setEnabled(esAdmin);
        btnUsuarios.setEnabled(esAdmin);
    }

    private void cambiarUsuarioSesion() {
        DialogoLogin login = new DialogoLogin(this, controlador);
        login.setVisible(true);
        if (login.isAutenticado()) {
            historialVistas.clear();
            activarYRefrescarVista(VISTA_MENU);
            actualizarEncabezadoYEstado();
        }
    }

    private void mostrarVistaAdminOEncargado(String vistaDestino) {
        if (!controlador.puedeGestionarProductosActual()) {
            JOptionPane.showMessageDialog(this,
                    "Esta sección requiere permisos de Administrador o Encargado.",
                    "Acceso Restringido", JOptionPane.WARNING_MESSAGE);
            return;
        }
        mostrarVista(vistaDestino);
    }

    private void mostrarVistaSoloAdmin(String vistaDestino) {
        if (!controlador.esAdminActual()) {
            JOptionPane.showMessageDialog(this,
                    "Esta sección requiere permisos de Administrador (rol ADMIN).",
                    "Acceso Restringido", JOptionPane.WARNING_MESSAGE);
            return;
        }
        mostrarVista(vistaDestino);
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
        if (VISTA_MENU.equals(nombreVista)) {
            actualizarEncabezadoYEstado();
        } else if (VISTA_NUEVA_VENTA.equals(nombreVista)) {
            panelNuevaVenta.alMostrarPanel();
        } else if (VISTA_CAJA.equals(nombreVista)) {
            panelCajaArqueo.alMostrarPanel();
        } else if (VISTA_CUENTAS_CORRIENTES.equals(nombreVista)) {
            panelCuentasCorrientes.alMostrarPanel();
        } else if (VISTA_GESTION_PRODUCTOS.equals(nombreVista)) {
            panelGestionProductos.alMostrarPanel();
        } else if (VISTA_CARGA_STOCK.equals(nombreVista)) {
            panelCargaStock.alMostrarPanel();
        } else if (VISTA_METRICAS.equals(nombreVista)) {
            panelMetricasNegocio.alMostrarPanel();
        } else if (VISTA_CONFIGURACION.equals(nombreVista)) {
            panelConfiguracion.alMostrarPanel();
        } else if (VISTA_USUARIOS.equals(nombreVista)) {
            panelGestionUsuarios.alMostrarPanel();
        }
        EstiloUI.aplicarTemaEnContenedor(this);
    }
}
