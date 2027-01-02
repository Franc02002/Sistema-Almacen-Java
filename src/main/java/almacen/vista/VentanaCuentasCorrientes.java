package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.DetalleVenta;
import almacen.modelo.PagoDeuda;
import almacen.modelo.Venta;
import almacen.util.MonedaUtil;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * Módulo integral de Cuentas Corrientes / Fiados adaptado a pantallas de 14 pulgadas:
 * - Las dos columnas (50% / 50%) usan barras elásticas (BorderLayout / GridLayout / GridBagLayout)
 *   para que ni el buscador de clientes, ni el saldo adeudado, ni la casilla de monto/nota de pago
 *   queden ocultos o superpuestos sin importar el ancho de la notebook.
 */
public class VentanaCuentasCorrientes extends JPanel {

    private static final DateTimeFormatter FMT_FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;

    private JLabel lblDeudaGlobalAlmacen;
    private JTextField txtBuscarCliente;
    private JCheckBox chkSoloConDeuda;
    private JTable tablaClientes;
    private DefaultTableModel modeloClientes;
    private List<ClienteDeudor> listaClientesCompleta;
    private List<ClienteDeudor> listaClientesVisibles;

    private JLabel lblClienteSeleccionado;
    private JLabel lblDatosContactoCliente;
    private JLabel lblDeudaClienteSeleccionado;

    private JTable tablaTicketsPendientes;
    private DefaultTableModel modeloTicketsPendientes;
    private List<Venta> ticketsPendientesClienteActual;

    private JTable tablaHistorialPagos;
    private DefaultTableModel modeloHistorialPagos;

    private JTable tablaHistorialCompras;
    private DefaultTableModel modeloHistorialCompras;
    private List<Venta> historialComprasClienteActual;

    private JTextField txtMontoPago;
    private JComboBox<String> cmbMedioPagoDeuda;
    private JTextField txtObservacionPago;

    public VentanaCuentasCorrientes(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        this.listaClientesCompleta = new ArrayList<>();
        this.listaClientesVisibles = new ArrayList<>();
        this.ticketsPendientesClienteActual = new ArrayList<>();
        this.historialComprasClienteActual = new ArrayList<>();
        configurarPanel();
        inicializarComponentes();
        alMostrarPanel();
    }

    private void configurarPanel() {
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(8, 8));
    }

    private void inicializarComponentes() {
        // 1. Barra de Encabezado con KPI de Deuda Global
        lblDeudaGlobalAlmacen = new JLabel("TOTAL FIADO: $ 0.00");
        lblDeudaGlobalAlmacen.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblDeudaGlobalAlmacen.setForeground(new Color(255, 213, 79));

        JPanel panelNorte = new JPanel(new BorderLayout());
        panelNorte.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(8, 12, 2, 12));

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "CUENTAS CORRIENTES / FIADOS",
                e -> {
                    if (navegador != null) {
                        navegador.volverAtras();
                    }
                },
                lblDeudaGlobalAlmacen
        );
        panelNorte.add(banner, BorderLayout.CENTER);
        add(panelNorte, BorderLayout.NORTH);

        JPanel panelCuerpo = new JPanel(new GridLayout(1, 2, 10, 0));
        panelCuerpo.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelCuerpo.setBorder(BorderFactory.createEmptyBorder(2, 12, 12, 12));

        // ================= COLUMNA IZQUIERDA: PADRÓN DE CLIENTES, BUSCADOR Y ABM SEGURO =================
        JPanel panelIzq = new JPanel(new BorderLayout(6, 6));
        panelIzq.setBackground(Color.WHITE);
        panelIzq.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        " 1. Clientes y Saldos Actualizados "),
                BorderFactory.createEmptyBorder(4, 8, 8, 8)
        ));

        JPanel panelSuperiorIzq = new JPanel(new BorderLayout(0, 6));
        panelSuperiorIzq.setOpaque(false);

        // Grilla de 4 columnas iguales: nunca envuelve ni oculta botones en pantallas de 14"
        JPanel barraAccionesClientes = new JPanel(new GridLayout(1, 4, 6, 0));
        barraAccionesClientes.setOpaque(false);

        JButton btnNuevoCliente = new JButton("+ Nuevo");
        btnNuevoCliente.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnNuevoCliente.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnNuevoCliente.setForeground(Color.WHITE);
        btnNuevoCliente.setFocusPainted(false);
        btnNuevoCliente.setToolTipText("Registrar nuevo cliente para cuenta corriente");

        JButton btnEditarCliente = new JButton("Editar Datos");
        btnEditarCliente.setFont(new Font("SansSerif", Font.BOLD, 12));

        JButton btnBajaCliente = new JButton("Dar de Baja");
        btnBajaCliente.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnBajaCliente.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);
        btnBajaCliente.setToolTipText("Solo permite archivar clientes cuyo saldo pendiente sea $0.00");

        JButton btnRefrescarClientes = new JButton("Actualizar");
        btnRefrescarClientes.setFont(new Font("SansSerif", Font.PLAIN, 12));

        barraAccionesClientes.add(btnNuevoCliente);
        barraAccionesClientes.add(btnEditarCliente);
        barraAccionesClientes.add(btnBajaCliente);
        barraAccionesClientes.add(btnRefrescarClientes);

        // Buscador elástico con BorderLayout (el campo de texto ocupa todo el centro flexible)
        JPanel barraBusquedaClientes = new JPanel(new BorderLayout(8, 0));
        barraBusquedaClientes.setBackground(new Color(245, 248, 252));
        barraBusquedaClientes.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(205, 216, 230), 1),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));

        JLabel lblBuscar = new JLabel("Buscar:");
        lblBuscar.setFont(new Font("SansSerif", Font.BOLD, 13));
        txtBuscarCliente = new JTextField();
        txtBuscarCliente.setFont(EstiloUI.FUENTE_CAMPO);
        txtBuscarCliente.setToolTipText("Filtrar por nombre, DNI o teléfono");

        chkSoloConDeuda = new JCheckBox("Solo con deuda", false);
        chkSoloConDeuda.setFont(new Font("SansSerif", Font.BOLD, 12));
        chkSoloConDeuda.setOpaque(false);

        barraBusquedaClientes.add(lblBuscar, BorderLayout.WEST);
        barraBusquedaClientes.add(txtBuscarCliente, BorderLayout.CENTER);
        barraBusquedaClientes.add(chkSoloConDeuda, BorderLayout.EAST);

        panelSuperiorIzq.add(barraAccionesClientes, BorderLayout.NORTH);
        panelSuperiorIzq.add(barraBusquedaClientes, BorderLayout.SOUTH);
        panelIzq.add(panelSuperiorIzq, BorderLayout.NORTH);

        String[] colsClientes = new String[] {
            "Nombre del Cliente", "DNI", "Teléfono", "Impagos", "DEUDA ($)"
        };
        modeloClientes = new DefaultTableModel(colsClientes, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaClientes = EstiloUI.crearTabla(modeloClientes);
        EstiloUI.configurarTabla(tablaClientes);
        tablaClientes.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tablaClientes.getColumnModel().getColumn(0).setPreferredWidth(180);
        tablaClientes.getColumnModel().getColumn(3).setMaxWidth(68);
        configurarRenderizadorDeudaClientes();
        panelIzq.add(new JScrollPane(tablaClientes), BorderLayout.CENTER);

        JLabel lblAyudaIzq = new JLabel("Seleccione un cliente para revisar su cuenta o registrar un cobro.");
        lblAyudaIzq.setFont(new Font("SansSerif", Font.ITALIC, 12));
        lblAyudaIzq.setForeground(Color.DARK_GRAY);
        panelIzq.add(lblAyudaIzq, BorderLayout.SOUTH);

        // ================= COLUMNA DERECHA: ESTADO DE CUENTA Y COBRO SEGURO =================
        JPanel panelDer = new JPanel(new BorderLayout(6, 6));
        panelDer.setBackground(Color.WHITE);
        panelDer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_EXITO, 2),
                        " 2. Estado de Cuenta e Imputación de Pagos "),
                BorderFactory.createEmptyBorder(4, 8, 8, 8)
        ));

        // Tarjeta resumen del cliente: info en CENTER (trunca con '...' si es muy largo) y saldo protegido en EAST
        JPanel cardCliente = new JPanel(new BorderLayout(10, 2));
        cardCliente.setBackground(new Color(255, 248, 232));
        cardCliente.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_ADVERTENCIA, 2),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)
        ));

        JPanel infoCliIzq = new JPanel(new GridLayout(2, 1, 0, 2));
        infoCliIzq.setOpaque(false);
        infoCliIzq.setMinimumSize(new Dimension(120, 38));
        lblClienteSeleccionado = new JLabel("Cliente: (Ninguno seleccionado)");
        lblClienteSeleccionado.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblDatosContactoCliente = new JLabel("Contacto / Dirección: —");
        lblDatosContactoCliente.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblDatosContactoCliente.setForeground(Color.DARK_GRAY);
        infoCliIzq.add(lblClienteSeleccionado);
        infoCliIzq.add(lblDatosContactoCliente);

        lblDeudaClienteSeleccionado = new JLabel("SALDO: $ 0.00", SwingConstants.RIGHT);
        lblDeudaClienteSeleccionado.setFont(new Font("SansSerif", Font.BOLD, 19));
        lblDeudaClienteSeleccionado.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);

        cardCliente.add(infoCliIzq, BorderLayout.CENTER);
        cardCliente.add(lblDeudaClienteSeleccionado, BorderLayout.EAST);
        panelDer.add(cardCliente, BorderLayout.NORTH);

        // Pestañas centrales: 1) Tickets Impagos (FIFO) | 2) Historial de Pagos | 3) Todas las Compras
        JTabbedPane tabsCuenta = new JTabbedPane();
        tabsCuenta.setFont(new Font("SansSerif", Font.BOLD, 13));

        // Tab 1: Tickets Pendientes
        JPanel panelTickets = new JPanel(new BorderLayout(4, 4));
        panelTickets.setBackground(Color.WHITE);
        String[] colsTickets = new String[] {
            "Ticket #", "Fecha y Hora", "Total Orig. ($)", "PENDIENTE ($)"
        };
        modeloTicketsPendientes = new DefaultTableModel(colsTickets, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaTicketsPendientes = EstiloUI.crearTabla(modeloTicketsPendientes);
        EstiloUI.configurarTabla(tablaTicketsPendientes);
        tablaTicketsPendientes.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        panelTickets.add(new JScrollPane(tablaTicketsPendientes), BorderLayout.CENTER);

        JButton btnVerProductosTicket = new JButton("Ver Productos del Ticket Seleccionado (o Doble Clic)");
        btnVerProductosTicket.setFont(new Font("SansSerif", Font.BOLD, 12));
        panelTickets.add(btnVerProductosTicket, BorderLayout.SOUTH);

        // Tab 2: Historial de Pagos / Recibos
        JPanel panelPagos = new JPanel(new BorderLayout(4, 4));
        panelPagos.setBackground(Color.WHITE);
        String[] colsPagos = new String[] {
            "Recibo #", "Fecha", "Entregado ($)", "Medio", "Deuda Ant.", "Restante", "Detalle"
        };
        modeloHistorialPagos = new DefaultTableModel(colsPagos, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaHistorialPagos = EstiloUI.crearTabla(modeloHistorialPagos);
        EstiloUI.configurarTabla(tablaHistorialPagos);
        panelPagos.add(new JScrollPane(tablaHistorialPagos), BorderLayout.CENTER);

        // Tab 3: Historial Completo de Compras del Cliente (Pendientes + Saldadas)
        JPanel panelCompras = new JPanel(new BorderLayout(4, 4));
        panelCompras.setBackground(Color.WHITE);
        String[] colsCompras = new String[] {
            "Ticket #", "Fecha y Hora", "Total ($)", "Saldo ($)", "Estado"
        };
        modeloHistorialCompras = new DefaultTableModel(colsCompras, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaHistorialCompras = EstiloUI.crearTabla(modeloHistorialCompras);
        EstiloUI.configurarTabla(tablaHistorialCompras);
        tablaHistorialCompras.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        panelCompras.add(new JScrollPane(tablaHistorialCompras), BorderLayout.CENTER);

        JButton btnVerProductosCompraHist = new JButton("Ver Productos de esta Compra (o Doble Clic)");
        btnVerProductosCompraHist.setFont(new Font("SansSerif", Font.BOLD, 12));
        panelCompras.add(btnVerProductosCompraHist, BorderLayout.SOUTH);

        tabsCuenta.addTab("Tickets Impagos (FIFO)", panelTickets);
        tabsCuenta.addTab("Pagos y Recibos", panelPagos);
        tabsCuenta.addTab("Todas sus Compras", panelCompras);
        panelDer.add(tabsCuenta, BorderLayout.CENTER);

        // Panel inferior en 2 filas explícitas de campos + fila de botones:
        // Garantiza visibilidad total de Entrega ($), Medio y Nota en media pantalla de 14"
        JPanel panelRegistrarPago = new JPanel(new BorderLayout(6, 6));
        panelRegistrarPago.setBackground(new Color(232, 245, 233));
        panelRegistrarPago.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_EXITO, 2),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));

        JPanel bloqueInputsPago = new JPanel(new GridLayout(2, 1, 0, 6));
        bloqueInputsPago.setOpaque(false);

        // Fila 1 de cobro: Entrega ($) + Medio de Pago
        JPanel filaMontoYMedio = new JPanel(new GridBagLayout());
        filaMontoYMedio.setOpaque(false);

        JLabel lblMonto = new JLabel("Entrega ($):");
        lblMonto.setFont(EstiloUI.FUENTE_SUBTITULO);
        txtMontoPago = new JTextField("0.00", 8);
        txtMontoPago.setFont(new Font("Monospaced", Font.BOLD, 17));
        txtMontoPago.setHorizontalAlignment(SwingConstants.RIGHT);
        txtMontoPago.setPreferredSize(new Dimension(125, 34));
        txtMontoPago.setMinimumSize(new Dimension(105, 32));
        txtMontoPago.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                BorderFactory.createEmptyBorder(2, 6, 2, 6)));

        JLabel lblMedio = new JLabel("Medio:");
        lblMedio.setFont(EstiloUI.FUENTE_ETIQUETA);
        cmbMedioPagoDeuda = new JComboBox<>(new String[] {
            "EFECTIVO", "TRANSFERENCIA / QR", "TARJETA DE DÉBITO"
        });
        cmbMedioPagoDeuda.setFont(new Font("SansSerif", Font.BOLD, 13));

        GridBagConstraints gbcP = new GridBagConstraints();
        gbcP.gridy = 0;
        gbcP.anchor = GridBagConstraints.WEST;

        gbcP.gridx = 0;
        gbcP.insets = new Insets(0, 0, 0, 6);
        filaMontoYMedio.add(lblMonto, gbcP);

        gbcP.gridx = 1;
        gbcP.insets = new Insets(0, 0, 0, 14);
        filaMontoYMedio.add(txtMontoPago, gbcP);

        gbcP.gridx = 2;
        gbcP.insets = new Insets(0, 0, 0, 6);
        filaMontoYMedio.add(lblMedio, gbcP);

        gbcP.gridx = 3;
        gbcP.weightx = 1.0;
        gbcP.fill = GridBagConstraints.HORIZONTAL;
        gbcP.insets = new Insets(0, 0, 0, 0);
        filaMontoYMedio.add(cmbMedioPagoDeuda, gbcP);

        // Fila 2 de cobro: Nota / Observación a ancho completo
        JPanel filaNotaPago = new JPanel(new BorderLayout(8, 0));
        filaNotaPago.setOpaque(false);
        JLabel lblObs = new JLabel("Nota / Detalle:");
        lblObs.setFont(EstiloUI.FUENTE_ETIQUETA);
        txtObservacionPago = new JTextField("Entrega a cuenta");
        txtObservacionPago.setFont(new Font("SansSerif", Font.PLAIN, 14));
        filaNotaPago.add(lblObs, BorderLayout.WEST);
        filaNotaPago.add(txtObservacionPago, BorderLayout.CENTER);

        bloqueInputsPago.add(filaMontoYMedio);
        bloqueInputsPago.add(filaNotaPago);

        JPanel filaBotonesPago = new JPanel(new GridLayout(1, 2, 8, 0));
        filaBotonesPago.setOpaque(false);

        JButton btnConfirmarPagoParcial = EstiloUI.crearBotonGrande(
                "REGISTRAR ENTREGA",
                "Imputa monto ingresado (FIFO)",
                EstiloUI.COLOR_BOTON_EXITO);
        btnConfirmarPagoParcial.setPreferredSize(new Dimension(200, 54));

        JButton btnSaldarTotalDirecto = EstiloUI.crearBotonGrande(
                "SALDAR DEUDA TOTAL",
                "Cancela 100% del saldo",
                EstiloUI.COLOR_BOTON_PRIMARIO);
        btnSaldarTotalDirecto.setPreferredSize(new Dimension(200, 54));

        filaBotonesPago.add(btnConfirmarPagoParcial);
        filaBotonesPago.add(btnSaldarTotalDirecto);

        panelRegistrarPago.add(bloqueInputsPago, BorderLayout.NORTH);
        panelRegistrarPago.add(filaBotonesPago, BorderLayout.CENTER);
        panelDer.add(panelRegistrarPago, BorderLayout.SOUTH);

        panelCuerpo.add(panelIzq);
        panelCuerpo.add(panelDer);
        add(panelCuerpo, BorderLayout.CENTER);

        // ================= EVENTOS =================
        tablaClientes.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                cargarDetalleClienteSeleccionado();
            }
        });

        txtBuscarCliente.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { aplicarFiltroTablaClientes(-1); }
            @Override public void removeUpdate(DocumentEvent e) { aplicarFiltroTablaClientes(-1); }
            @Override public void changedUpdate(DocumentEvent e) { aplicarFiltroTablaClientes(-1); }
        });

        chkSoloConDeuda.addActionListener(e -> aplicarFiltroTablaClientes(-1));

        btnNuevoCliente.addActionListener(e -> mostrarDialogoFormularioCliente(null));
        btnEditarCliente.addActionListener(e -> {
            ClienteDeudor sel = obtenerClienteSeleccionadoEnTabla();
            if (sel == null) {
                JOptionPane.showMessageDialog(this, "Seleccione primero un cliente en la tabla izquierda.");
                return;
            }
            mostrarDialogoFormularioCliente(sel);
        });
        btnBajaCliente.addActionListener(e -> darDeBajaClienteSeleccionado());
        btnRefrescarClientes.addActionListener(e -> alMostrarPanel());

        btnVerProductosTicket.addActionListener(e -> {
            int fila = tablaTicketsPendientes.getSelectedRow();
            if (fila < 0 || fila >= ticketsPendientesClienteActual.size()) {
                JOptionPane.showMessageDialog(this, "Seleccione primero un ticket pendiente.");
                return;
            }
            mostrarDialogoProductosDeVenta(ticketsPendientesClienteActual.get(fila));
        });

        tablaTicketsPendientes.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int fila = tablaTicketsPendientes.getSelectedRow();
                if (e.getClickCount() == 2 && fila >= 0 && fila < ticketsPendientesClienteActual.size()) {
                    mostrarDialogoProductosDeVenta(ticketsPendientesClienteActual.get(fila));
                }
            }
        });

        btnVerProductosCompraHist.addActionListener(e -> {
            int fila = tablaHistorialCompras.getSelectedRow();
            if (fila < 0 || fila >= historialComprasClienteActual.size()) {
                JOptionPane.showMessageDialog(this, "Seleccione primero una compra en la tabla.");
                return;
            }
            mostrarDialogoProductosDeVenta(historialComprasClienteActual.get(fila));
        });

        tablaHistorialCompras.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int fila = tablaHistorialCompras.getSelectedRow();
                if (e.getClickCount() == 2 && fila >= 0 && fila < historialComprasClienteActual.size()) {
                    mostrarDialogoProductosDeVenta(historialComprasClienteActual.get(fila));
                }
            }
        });

        btnConfirmarPagoParcial.addActionListener(e -> procesarPagoCliente(false));
        btnSaldarTotalDirecto.addActionListener(e -> procesarPagoCliente(true));
    }

    private void configurarRenderizadorDeudaClientes() {
        tablaClientes.getColumnModel().getColumn(4).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(
                        table, value, isSelected, hasFocus, row, column);
                lbl.setHorizontalAlignment(SwingConstants.RIGHT);
                lbl.setFont(new Font("SansSerif", Font.BOLD, 14));
                if (row >= 0 && row < listaClientesVisibles.size()) {
                    boolean debe = listaClientesVisibles.get(row).getDeudaTotalActualDecimal()
                            .compareTo(BigDecimal.ZERO) > 0;
                    if (!isSelected) {
                        lbl.setBackground(EstiloUI.colorTablaFondo());
                        lbl.setForeground(debe ? EstiloUI.colorTextoPeligro() : EstiloUI.colorTextoExito());
                    }
                }
                return lbl;
            }
        });
    }

    public void alMostrarPanel() {
        ClienteDeudor previo = obtenerClienteSeleccionadoEnTabla();
        int idPrevio = previo != null ? previo.getIdCliente() : -1;

        listaClientesCompleta = controlador.obtenerClientesConDeuda();
        double totalCalle = controlador.obtenerTotalFiadoPendiente();
        lblDeudaGlobalAlmacen.setText(String.format("TOTAL POR COBRAR: $ %.2f", Double.valueOf(totalCalle)));

        aplicarFiltroTablaClientes(idPrevio);
    }

    private void aplicarFiltroTablaClientes(int idPreferidoSeleccion) {
        int idRecordado = idPreferidoSeleccion;
        if (idRecordado <= 0) {
            ClienteDeudor actual = obtenerClienteSeleccionadoEnTabla();
            if (actual != null) {
                idRecordado = actual.getIdCliente();
            }
        }

        modeloClientes.setRowCount(0);
        listaClientesVisibles.clear();

        String filtro = txtBuscarCliente != null ? txtBuscarCliente.getText().trim().toLowerCase() : "";
        boolean soloDeudores = chkSoloConDeuda != null && chkSoloConDeuda.isSelected();

        int filaASeleccionar = -1;
        for (int i = 0; i < listaClientesCompleta.size(); i++) {
            ClienteDeudor c = listaClientesCompleta.get(i);
            if (soloDeudores && c.getDeudaTotalActualDecimal().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (!filtro.isEmpty()) {
                boolean coincide = c.getNombreCompleto().toLowerCase().contains(filtro)
                        || c.getDocumentoDni().toLowerCase().contains(filtro)
                        || c.getTelefono().toLowerCase().contains(filtro);
                if (!coincide) {
                    continue;
                }
            }

            if (c.getIdCliente() == idRecordado) {
                filaASeleccionar = listaClientesVisibles.size();
            }
            listaClientesVisibles.add(c);
            modeloClientes.addRow(new Object[] {
                c.getNombreCompleto(),
                c.getDocumentoDni(),
                c.getTelefono(),
                Integer.valueOf(c.getCantidadTicketsPendientes()),
                String.format("$ %.2f", Double.valueOf(c.getDeudaTotalActual()))
            });
        }

        if (filaASeleccionar >= 0) {
            tablaClientes.setRowSelectionInterval(filaASeleccionar, filaASeleccionar);
        } else if (!listaClientesVisibles.isEmpty()) {
            tablaClientes.setRowSelectionInterval(0, 0);
        } else {
            cargarDetalleClienteSeleccionado();
        }
    }

    private ClienteDeudor obtenerClienteSeleccionadoEnTabla() {
        int filaVista = tablaClientes.getSelectedRow();
        if (filaVista < 0) {
            return null;
        }
        int filaModelo = tablaClientes.convertRowIndexToModel(filaVista);
        if (filaModelo >= 0 && filaModelo < listaClientesVisibles.size()) {
            return listaClientesVisibles.get(filaModelo);
        }
        return null;
    }

    private void cargarDetalleClienteSeleccionado() {
        ClienteDeudor cli = obtenerClienteSeleccionadoEnTabla();
        modeloTicketsPendientes.setRowCount(0);
        modeloHistorialPagos.setRowCount(0);
        modeloHistorialCompras.setRowCount(0);
        ticketsPendientesClienteActual.clear();
        historialComprasClienteActual.clear();

        if (cli == null) {
            lblClienteSeleccionado.setText("Cliente: (Ninguno seleccionado)");
            lblClienteSeleccionado.setToolTipText(null);
            lblDatosContactoCliente.setText("Contacto / Dirección: —");
            lblDatosContactoCliente.setToolTipText(null);
            lblDeudaClienteSeleccionado.setText("SALDO: $ 0.00");
            return;
        }

        String tituloCli = "Cliente: " + cli.getNombreCompleto()
                + (cli.getDocumentoDni().isEmpty() ? "" : " (DNI " + cli.getDocumentoDni() + ")");
        lblClienteSeleccionado.setText(tituloCli);
        lblClienteSeleccionado.setToolTipText(tituloCli);

        String telTxt = cli.getTelefono().isEmpty() ? "Sin tel." : cli.getTelefono();
        String dirTxt = cli.getDireccion().isEmpty() ? "Sin dirección" : cli.getDireccion();
        String contactoTxt = "Tel: " + telTxt + "  |  Dir: " + dirTxt;
        lblDatosContactoCliente.setText(contactoTxt);
        lblDatosContactoCliente.setToolTipText(contactoTxt);

        boolean tieneDeuda = cli.getDeudaTotalActualDecimal().compareTo(BigDecimal.ZERO) > 0;
        lblDeudaClienteSeleccionado.setForeground(tieneDeuda ? EstiloUI.COLOR_BOTON_PELIGRO : new Color(46, 125, 50));
        lblDeudaClienteSeleccionado.setText(tieneDeuda
                ? String.format("DEUDA: $ %.2f", Double.valueOf(cli.getDeudaTotalActual()))
                : "AL DÍA ($ 0.00)");

        ticketsPendientesClienteActual = controlador.obtenerTicketsPendientesDeCliente(cli.getIdCliente());
        for (int i = 0; i < ticketsPendientesClienteActual.size(); i++) {
            Venta v = ticketsPendientesClienteActual.get(i);
            String fechaFmt = v.getFechaHora() != null
                    ? v.getFechaHora().toLocalDateTime().format(FMT_FECHA_HORA)
                    : "";
            modeloTicketsPendientes.addRow(new Object[] {
                "#" + v.getIdVenta(),
                fechaFmt,
                String.format("$ %.2f", Double.valueOf(v.getMontoTotal())),
                String.format("$ %.2f", Double.valueOf(v.getSaldoPendiente()))
            });
        }

        List<PagoDeuda> pagos = controlador.obtenerHistorialPagosDeCliente(cli.getIdCliente());
        for (int i = 0; i < pagos.size(); i++) {
            PagoDeuda p = pagos.get(i);
            String fechaFmt = p.getFechaHora() != null
                    ? p.getFechaHora().toLocalDateTime().format(FMT_FECHA_HORA)
                    : "";
            modeloHistorialPagos.addRow(new Object[] {
                "#" + p.getIdPago(),
                fechaFmt,
                String.format("$ %.2f", Double.valueOf(p.getMontoEntregado())),
                p.getMetodoPago(),
                String.format("$ %.2f", Double.valueOf(p.getSaldoAnterior())),
                String.format("$ %.2f", Double.valueOf(p.getSaldoRestante())),
                p.getObservacion()
            });
        }

        historialComprasClienteActual = controlador.obtenerHistorialCompletoVentasDeCliente(cli.getIdCliente());
        for (int i = 0; i < historialComprasClienteActual.size(); i++) {
            Venta v = historialComprasClienteActual.get(i);
            String fechaFmt = v.getFechaHora() != null
                    ? v.getFechaHora().toLocalDateTime().format(FMT_FECHA_HORA)
                    : "";
            modeloHistorialCompras.addRow(new Object[] {
                "#" + v.getIdVenta(),
                fechaFmt,
                String.format("$ %.2f", Double.valueOf(v.getMontoTotal())),
                String.format("$ %.2f", Double.valueOf(v.getSaldoPendiente())),
                v.getEstadoPago()
            });
        }
    }

    private void mostrarDialogoFormularioCliente(ClienteDeudor existente) {
        boolean esEdicion = (existente != null);
        JTextField txtNombre = new JTextField(esEdicion ? existente.getNombreCompleto() : "", 18);
        JTextField txtDni = new JTextField(esEdicion ? existente.getDocumentoDni() : "", 14);
        JTextField txtTel = new JTextField(esEdicion ? existente.getTelefono() : "", 14);
        JTextField txtDir = new JTextField(esEdicion ? existente.getDireccion() : "", 18);

        JPanel panelForm = new JPanel(new GridLayout(4, 2, 8, 8));
        panelForm.add(new JLabel("Nombre y Apellido (*):"));
        panelForm.add(txtNombre);
        panelForm.add(new JLabel("DNI / Documento:"));
        panelForm.add(txtDni);
        panelForm.add(new JLabel("Teléfono / WhatsApp:"));
        panelForm.add(txtTel);
        panelForm.add(new JLabel("Dirección:"));
        panelForm.add(txtDir);

        int op = JOptionPane.showConfirmDialog(this, panelForm,
                esEdicion ? "Editar Datos del Cliente" : "Alta de Cliente para Cuenta Corriente (Fiado)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (op == JOptionPane.OK_OPTION) {
            String rta = esEdicion
                    ? controlador.actualizarClienteDeudor(
                            existente.getIdCliente(),
                            txtNombre.getText(), txtDni.getText(), txtTel.getText(), txtDir.getText())
                    : controlador.registrarNuevoClienteDeudor(
                            txtNombre.getText(), txtDni.getText(), txtTel.getText(), txtDir.getText());
            if (rta.startsWith("OK:")) {
                alMostrarPanel();
                JOptionPane.showMessageDialog(this, rta, "Cliente Guardado", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this, rta, "Validación", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    private void darDeBajaClienteSeleccionado() {
        ClienteDeudor cli = obtenerClienteSeleccionadoEnTabla();
        if (cli == null) {
            JOptionPane.showMessageDialog(this, "Seleccione primero un cliente en la tabla izquierda.");
            return;
        }
        if (cli.getDeudaTotalActualDecimal().compareTo(BigDecimal.ZERO) > 0) {
            JOptionPane.showMessageDialog(this,
                    String.format("No se puede dar de baja a '%s' porque mantiene una deuda pendiente de $ %.2f.\n"
                            + "Primero registre la cancelación de su saldo.",
                            cli.getNombreCompleto(), Double.valueOf(cli.getDeudaTotalActual())),
                    "Baja Bloqueada por Saldo Pendiente",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        int conf = JOptionPane.showConfirmDialog(this,
                "¿Confirma dar de baja de la lista activa a '" + cli.getNombreCompleto() + "' (Saldo $0.00)?\n"
                + "(Su historial contable de tickets y recibos previos se conserva intacto en la base de datos).",
                "Confirmar Baja de Cliente",
                JOptionPane.YES_NO_OPTION);
        if (conf == JOptionPane.YES_OPTION) {
            String rta = controlador.darDeBajaClienteDeudor(cli.getIdCliente());
            if (rta.startsWith("OK:")) {
                alMostrarPanel();
                JOptionPane.showMessageDialog(this, rta, "Cliente Dado de Baja", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this, rta, "Atención", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    private void mostrarDialogoProductosDeVenta(Venta v) {
        Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
        final JDialog dialogo = new JDialog(
                ventanaPadre,
                "Detalle del Ticket #" + v.getIdVenta(),
                JDialog.ModalityType.APPLICATION_MODAL);
        dialogo.setLayout(new BorderLayout(8, 8));

        String fechaFmt = v.getFechaHora() != null
                ? v.getFechaHora().toLocalDateTime().format(FMT_FECHA_HORA)
                : "";
        JLabel lblCabecera = new JLabel(String.format(
                "<html><b>Ticket #%d</b> &nbsp;|&nbsp; Fecha: %s &nbsp;|&nbsp; Total: $ %.2f &nbsp;|&nbsp; Saldo: $ %.2f (%s)</html>",
                Integer.valueOf(v.getIdVenta()),
                fechaFmt,
                Double.valueOf(v.getMontoTotal()),
                Double.valueOf(v.getSaldoPendiente()),
                v.getEstadoPago()));
        lblCabecera.setFont(new Font("SansSerif", Font.PLAIN, 14));
        lblCabecera.setBorder(BorderFactory.createEmptyBorder(10, 12, 6, 12));
        dialogo.add(lblCabecera, BorderLayout.NORTH);

        String[] cols = new String[] {"#", "Producto", "Cant. / Peso", "Precio Base ($)", "Subtotal ($)"};
        DefaultTableModel mod = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        List<DetalleVenta> dets = v.getDetalles();
        for (int i = 0; i < dets.size(); i++) {
            DetalleVenta d = dets.get(i);
            String cant = d.esItemPorPeso()
                    ? String.format("%.3f Kg (%d gr)", Double.valueOf(d.getKilosVendidos()), Integer.valueOf(d.getGramosVendidos()))
                    : (d.getCantidad() + " u.");
            mod.addRow(new Object[] {
                Integer.valueOf(i + 1),
                d.getNombreProducto(),
                cant,
                String.format("$ %.2f", Double.valueOf(d.getPrecioUnitarioHistorico())),
                String.format("$ %.2f", Double.valueOf(d.getSubtotal()))
            });
        }
        JTable tabla = EstiloUI.crearTabla(mod);
        EstiloUI.configurarTabla(tabla);
        tabla.getColumnModel().getColumn(0).setMaxWidth(45);
        tabla.getColumnModel().getColumn(1).setPreferredWidth(280);
        JScrollPane scroll = new JScrollPane(tabla);
        scroll.setPreferredSize(new Dimension(620, 260));
        dialogo.add(scroll, BorderLayout.CENTER);

        JPanel pie = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnCerrar = new JButton("Cerrar");
        btnCerrar.addActionListener(e -> dialogo.dispose());
        pie.add(btnCerrar);
        dialogo.add(pie, BorderLayout.SOUTH);

        EstiloUI.ajustarDialogoAPantalla(dialogo, this, 680, 400, 540, 320);
        dialogo.setVisible(true);
    }

    private void procesarPagoCliente(boolean saldarTodoDirecto) {
        ClienteDeudor cli = obtenerClienteSeleccionadoEnTabla();
        if (cli == null) {
            JOptionPane.showMessageDialog(this, "Seleccione primero un cliente en la tabla izquierda.");
            return;
        }
        BigDecimal deudaActual = cli.getDeudaTotalActualDecimal();
        if (deudaActual.compareTo(BigDecimal.ZERO) <= 0) {
            JOptionPane.showMessageDialog(this,
                    "El cliente '" + cli.getNombreCompleto() + "' se encuentra al día ($0.00).");
            return;
        }

        try {
            BigDecimal montoDecimal;
            String nota;
            if (saldarTodoDirecto) {
                montoDecimal = deudaActual;
                nota = "Cancelación total de deuda";
                txtMontoPago.setText(String.format("%.2f", Double.valueOf(deudaActual.doubleValue())).replace(",", "."));
            } else {
                double montoCrudo = Double.parseDouble(txtMontoPago.getText().trim().replace("$", "").replace(",", "."));
                montoDecimal = MonedaUtil.redondearMoneda(montoCrudo);
                nota = txtObservacionPago.getText().trim();
            }

            if (montoDecimal.compareTo(BigDecimal.ZERO) <= 0) {
                JOptionPane.showMessageDialog(this, "El monto a entregar debe ser mayor a $0.00.");
                return;
            }
            if (montoDecimal.compareTo(deudaActual) > 0) {
                JOptionPane.showMessageDialog(this,
                        String.format("El monto ingresado ($ %.2f) supera la deuda actual del cliente ($ %.2f).",
                                Double.valueOf(montoDecimal.doubleValue()),
                                Double.valueOf(deudaActual.doubleValue())),
                        "Monto Excede Deuda", JOptionPane.WARNING_MESSAGE);
                return;
            }

            String medio = (String) cmbMedioPagoDeuda.getSelectedItem();
            BigDecimal saldoProyectado = MonedaUtil.maximoCeroMoneda(deudaActual.subtract(montoDecimal));

            int confirmar = JOptionPane.showConfirmDialog(
                    this,
                    String.format(
                            "¿Confirma registrar el siguiente cobro de Cuenta Corriente?\n\n"
                            + "Cliente         : %s\n"
                            + "Deuda Actual    : $ %.2f\n"
                            + "Monto a Cobrar  : $ %.2f (%s)\n"
                            + "Saldo Restante  : $ %.2f",
                            cli.getNombreCompleto(),
                            Double.valueOf(deudaActual.doubleValue()),
                            Double.valueOf(montoDecimal.doubleValue()),
                            medio,
                            Double.valueOf(saldoProyectado.doubleValue())),
                    "Confirmar Cobro de Fiado",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE
            );
            if (confirmar != JOptionPane.YES_OPTION) {
                return;
            }

            PagoDeuda recibo = controlador.registrarPagoDeudaCliente(
                    cli.getIdCliente(), montoDecimal.doubleValue(), medio, nota);
            if (recibo != null) {
                String resumenRecibo = String.format(
                        "RECIBO DE CUENTA CORRIENTE N° %d\n"
                        + "----------------------------------------------------\n"
                        + "Cliente          : %s\n"
                        + "Deuda Anterior   : $ %.2f\n"
                        + "Monto Entregado  : $ %.2f (%s)\n"
                        + "SALDO RESTANTE   : $ %.2f\n"
                        + "----------------------------------------------------\n"
                        + "Imputación FIFO:\n%s",
                        Integer.valueOf(recibo.getIdPago()),
                        cli.getNombreCompleto(),
                        Double.valueOf(recibo.getSaldoAnterior()),
                        Double.valueOf(recibo.getMontoEntregado()),
                        recibo.getMetodoPago(),
                        Double.valueOf(recibo.getSaldoRestante()),
                        recibo.getObservacion()
                );
                txtMontoPago.setText("0.00");
                txtObservacionPago.setText("Entrega a cuenta");
                alMostrarPanel();
                String textoTicketRecibo = controlador.formatearReciboFiado(recibo, cli.getNombreCompleto());
                Object[] opciones = new Object[] { "Imprimir Recibo / PDF", "Cerrar" };
                int resp = JOptionPane.showOptionDialog(this, resumenRecibo,
                        "Pago Registrado con Éxito",
                        JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE,
                        null, opciones, opciones[1]);
                if (resp == 0) {
                    try {
                        controlador.imprimirComprobante(textoTicketRecibo, "Recibo Fiado #" + recibo.getIdPago());
                    } catch (java.awt.print.PrinterException exPrint) {
                        JOptionPane.showMessageDialog(this,
                                "Error al imprimir el recibo: " + exPrint.getMessage(),
                                "Error de Impresión", JOptionPane.ERROR_MESSAGE);
                    }
                }
            } else {
                JOptionPane.showMessageDialog(this,
                        "No se pudo registrar el pago. Verifique el monto ingresado.",
                        "Error Transaccional", JOptionPane.ERROR_MESSAGE);
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "Ingrese un monto numérico válido (ej. 1500.00).",
                    "Formato Inválido", JOptionPane.ERROR_MESSAGE);
        }
    }
}
