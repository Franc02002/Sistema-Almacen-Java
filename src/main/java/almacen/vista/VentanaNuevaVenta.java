package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.DetalleVenta;
import almacen.modelo.PagoVenta;
import almacen.modelo.Producto;
import almacen.modelo.ResultadoCobroMP;
import almacen.modelo.Usuario;
import almacen.modelo.Venta;
import almacen.util.MonedaUtil;
import java.awt.print.PrinterException;
import java.util.Arrays;
import javax.swing.JPasswordField;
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
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SpinnerDateModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumnModel;
import javax.swing.table.TableRowSorter;

/**
 * Vista de "Nueva Venta" (Punto de Venta / Caja) optimizada para notebooks de 14 pulgadas:
 * - Barra de escáner/búsqueda elástica (GridBagLayout) donde el campo de texto se adapta al ancho
 *   disponible sin empujar ni ocultar los botones de acción.
 * - Pie de totales apilado en 2 filas a la izquierda y TOTAL destacado a la derecha (BorderLayout.EAST),
 *   evitando cualquier superposición entre "+ Nuevo Cliente" (modo FIADO) y el monto total a pagar.
 * - Modales de Catálogo e Historial de Tickets por Fecha adaptados al área útil de pantalla.
 */
public class VentanaNuevaVenta extends JPanel {

    private static final DateTimeFormatter FMT_FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DateTimeFormatter FMT_SOLO_HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter FMT_SOLO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;
    private JTextField txtCodigoBarras;
    private JSpinner spnCantidad;
    private JTable tablaVenta;
    private DefaultTableModel modeloTabla;
    private JLabel lblTotalPagar;
    private JLabel lblCantidadUnidades;
    private JLabel lblEstadoEscaneo;
    private JComboBox<String> cmbMetodoPago;
    private JPanel panelClienteFiado;
    private JComboBox<ClienteDeudor> cmbClienteDeudor;

    public VentanaNuevaVenta(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        configurarPanel();
        inicializarComponentes();
        registrarAtajosGlobalesTeclado();
        actualizarVistaVenta();
    }

    private void configurarPanel() {
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(8, 8));
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                enfocarCampoCodigoBarras();
            }
        });
    }

    private void inicializarComponentes() {
        // 1. PANEL SUPERIOR: Encabezado + Entrada unificada elástica (Escáner o Nombre de Producto)
        JPanel panelNorte = new JPanel(new BorderLayout(6, 6));
        panelNorte.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(8, 12, 2, 12));

        JButton btnIrCuentas = new JButton("Cuentas Corrientes (Fiado)");
        btnIrCuentas.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnIrCuentas.setBackground(EstiloUI.COLOR_BOTON_MORADO);
        btnIrCuentas.setForeground(Color.WHITE);
        btnIrCuentas.setFocusPainted(false);
        btnIrCuentas.addActionListener(e -> {
            if (navegador != null) {
                navegador.mostrarVista(VentanaMenuPrincipal.VISTA_CUENTAS_CORRIENTES);
            }
        });

        JPanel bannerTitulo = EstiloUI.crearBarraEncabezadoSeccion(
                "CAJA / PUNTO DE VENTA",
                e -> {
                    if (navegador != null) {
                        navegador.volverAtras();
                    }
                },
                btnIrCuentas
        );
        panelNorte.add(bannerTitulo, BorderLayout.NORTH);

        JPanel panelEscaner = new JPanel(new GridBagLayout());
        panelEscaner.setBackground(Color.WHITE);
        panelEscaner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        " Escáner o Búsqueda Rápida (Escanee el código o escriba el nombre y presione Enter) "),
                BorderFactory.createEmptyBorder(4, 8, 6, 8)
        ));

        JLabel lblCod = new JLabel("Producto / Escáner:");
        lblCod.setFont(EstiloUI.FUENTE_SUBTITULO);
        txtCodigoBarras = new JTextField();
        txtCodigoBarras.setFont(new Font("SansSerif", Font.BOLD, 18));
        txtCodigoBarras.setPreferredSize(new Dimension(220, 38));
        txtCodigoBarras.setMinimumSize(new Dimension(140, 36));
        txtCodigoBarras.setToolTipText("Pase el lector de barras o escriba el nombre del producto (ej: Manaos) y presione Enter");

        JLabel lblCant = new JLabel("Unid.:");
        lblCant.setFont(EstiloUI.FUENTE_ETIQUETA);
        spnCantidad = new JSpinner(new SpinnerNumberModel(1, 1, 999, 1));
        spnCantidad.setFont(new Font("SansSerif", Font.BOLD, 16));
        spnCantidad.setPreferredSize(new Dimension(70, 38));
        spnCantidad.setMinimumSize(new Dimension(64, 36));

        JButton btnAgregarManual = EstiloUI.crearBotonGrande(
                "AGREGAR [ENTER]",
                "Suma ítem o busca",
                EstiloUI.COLOR_BOTON_PRIMARIO);
        btnAgregarManual.setPreferredSize(new Dimension(190, 50));

        JButton btnBuscarCatalogo = EstiloUI.crearBotonGrande(
                "CATÁLOGO [F2]",
                "Buscar por nombre",
                EstiloUI.COLOR_BOTON_NEUTRO);
        btnBuscarCatalogo.setPreferredSize(new Dimension(180, 50));

        GridBagConstraints gbcE = new GridBagConstraints();
        gbcE.gridy = 0;
        gbcE.anchor = GridBagConstraints.CENTER;

        gbcE.gridx = 0;
        gbcE.insets = new Insets(0, 2, 0, 8);
        panelEscaner.add(lblCod, gbcE);

        gbcE.gridx = 1;
        gbcE.weightx = 1.0;
        gbcE.fill = GridBagConstraints.HORIZONTAL;
        gbcE.insets = new Insets(0, 0, 0, 10);
        panelEscaner.add(txtCodigoBarras, gbcE);

        gbcE.gridx = 2;
        gbcE.weightx = 0.0;
        gbcE.fill = GridBagConstraints.NONE;
        gbcE.insets = new Insets(0, 0, 0, 6);
        panelEscaner.add(lblCant, gbcE);

        gbcE.gridx = 3;
        gbcE.insets = new Insets(0, 0, 0, 10);
        panelEscaner.add(spnCantidad, gbcE);

        gbcE.gridx = 4;
        gbcE.insets = new Insets(0, 0, 0, 8);
        panelEscaner.add(btnAgregarManual, gbcE);

        gbcE.gridx = 5;
        gbcE.insets = new Insets(0, 0, 0, 2);
        panelEscaner.add(btnBuscarCatalogo, gbcE);

        panelNorte.add(panelEscaner, BorderLayout.CENTER);

        lblEstadoEscaneo = new JLabel(
                "Listo para vender. Tip: Doble Clic para editar renglón, '+' / '-' para ajustar unidades o 'Supr' para quitar.");
        lblEstadoEscaneo.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblEstadoEscaneo.setForeground(new Color(25, 118, 210));
        panelNorte.add(lblEstadoEscaneo, BorderLayout.SOUTH);

        add(panelNorte, BorderLayout.NORTH);

        // 2. PANEL CENTRAL: Carrito limpio SIN columna de código de barras y con tipografía de alta visibilidad
        JPanel panelCentro = new JPanel(new BorderLayout(6, 6));
        panelCentro.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelCentro.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));

        String[] columnas = new String[] {
            "#", "Producto", "Cant. / Peso", "Precio Unit. ($)", "Subtotal ($)"
        };
        modeloTabla = new DefaultTableModel(columnas, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tablaVenta = EstiloUI.crearTabla(modeloTabla);
        configurarTablaCarritoAltaVisibilidad();

        JScrollPane scrollTabla = new JScrollPane(tablaVenta);
        scrollTabla.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(180, 190, 205), 1),
                " Ticket Actual (Doble clic en un producto para cambiar cantidad/monto | Tecla Supr para quitar) "));
        panelCentro.add(scrollTabla, BorderLayout.CENTER);

        add(panelCentro, BorderLayout.CENTER);

        // 3. PANEL INFERIOR: Medio de Pago (en 2 filas limpias sin chocar con TOTAL) + Botonera 14"
        JPanel panelSur = new JPanel(new BorderLayout(8, 8));
        panelSur.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelSur.setBorder(BorderFactory.createEmptyBorder(2, 12, 10, 12));

        JPanel panelTotales = new JPanel(new BorderLayout(16, 4));
        panelTotales.setBackground(new Color(232, 245, 233));
        panelTotales.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_EXITO, 2),
                BorderFactory.createEmptyBorder(8, 14, 8, 14)
        ));

        // Columna izquierda en CENTER apilada verticalmente:
        // Fila 1: Renglones/Ítems + Medio de Pago
        // Fila 2: Selector de Cliente Fiado + botón "+ Nuevo Cliente" (aparece debajo, nunca encima del TOTAL)
        JPanel panelIzqTotales = new JPanel();
        panelIzqTotales.setLayout(new BoxLayout(panelIzqTotales, BoxLayout.Y_AXIS));
        panelIzqTotales.setOpaque(false);

        JPanel filaMedioPago = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        filaMedioPago.setOpaque(false);
        filaMedioPago.setAlignmentX(Component.LEFT_ALIGNMENT);

        lblCantidadUnidades = new JLabel("Ítems: 0");
        lblCantidadUnidades.setFont(new Font("SansSerif", Font.BOLD, 15));

        JLabel lblPago = new JLabel("  Medio de Pago:");
        lblPago.setFont(new Font("SansSerif", Font.BOLD, 15));
        cmbMetodoPago = new JComboBox<>(new String[] {
            "EFECTIVO",
            "MERCADO PAGO QR",
            "TARJETA DE DÉBITO/CREDITO",
            "TRANSFERENCIA",
            "PAGO MIXTO",
            "FIADO"
        });
        cmbMetodoPago.setFont(new Font("SansSerif", Font.BOLD, 15));

        filaMedioPago.add(lblCantidadUnidades);
        filaMedioPago.add(lblPago);
        filaMedioPago.add(cmbMetodoPago);

        panelClienteFiado = new JPanel(new GridBagLayout());
        panelClienteFiado.setOpaque(false);
        panelClienteFiado.setAlignmentX(Component.LEFT_ALIGNMENT);
        panelClienteFiado.setBorder(BorderFactory.createEmptyBorder(4, 10, 2, 4));

        JLabel lblCli = new JLabel("Cliente Fiado:");
        lblCli.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblCli.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);

        cmbClienteDeudor = new JComboBox<>();
        cmbClienteDeudor.setPreferredSize(new Dimension(250, 32));
        cmbClienteDeudor.setMinimumSize(new Dimension(160, 30));
        cmbClienteDeudor.setFont(new Font("SansSerif", Font.BOLD, 14));

        JButton btnNuevoClienteRapido = new JButton("+ Nuevo Cliente");
        btnNuevoClienteRapido.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnNuevoClienteRapido.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnNuevoClienteRapido.setForeground(Color.WHITE);
        btnNuevoClienteRapido.setFocusPainted(false);

        GridBagConstraints gbcFiado = new GridBagConstraints();
        gbcFiado.gridy = 0;
        gbcFiado.anchor = GridBagConstraints.WEST;

        gbcFiado.gridx = 0;
        gbcFiado.insets = new Insets(0, 0, 0, 8);
        panelClienteFiado.add(lblCli, gbcFiado);

        gbcFiado.gridx = 1;
        gbcFiado.weightx = 1.0;
        gbcFiado.fill = GridBagConstraints.HORIZONTAL;
        gbcFiado.insets = new Insets(0, 0, 0, 8);
        panelClienteFiado.add(cmbClienteDeudor, gbcFiado);

        gbcFiado.gridx = 2;
        gbcFiado.weightx = 0.0;
        gbcFiado.fill = GridBagConstraints.NONE;
        gbcFiado.insets = new Insets(0, 0, 0, 8);
        panelClienteFiado.add(btnNuevoClienteRapido, gbcFiado);

        // Espaciador elástico para que el combo no se estire de más en monitores anchos
        GridBagConstraints gbcSpacer = new GridBagConstraints();
        gbcSpacer.gridx = 3;
        gbcSpacer.gridy = 0;
        gbcSpacer.weightx = 1.5;
        gbcSpacer.fill = GridBagConstraints.HORIZONTAL;
        JPanel spacerFiado = new JPanel();
        spacerFiado.setOpaque(false);
        panelClienteFiado.add(spacerFiado, gbcSpacer);

        panelClienteFiado.setVisible(false);

        panelIzqTotales.add(filaMedioPago);
        panelIzqTotales.add(panelClienteFiado);

        lblTotalPagar = new JLabel("TOTAL: $ 0.00");
        lblTotalPagar.setFont(EstiloUI.FUENTE_TOTAL_GIGANTE);
        lblTotalPagar.setForeground(EstiloUI.colorTextoExito());
        lblTotalPagar.setHorizontalAlignment(SwingConstants.RIGHT);
        lblTotalPagar.setVerticalAlignment(SwingConstants.CENTER);
        lblTotalPagar.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 2));

        panelTotales.add(panelIzqTotales, BorderLayout.CENTER);
        panelTotales.add(lblTotalPagar, BorderLayout.EAST);
        panelSur.add(panelTotales, BorderLayout.NORTH);

        JPanel panelBotonesGrandes = new JPanel(new GridLayout(1, 6, 8, 0));
        panelBotonesGrandes.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JButton btnCambiarCant = EstiloUI.crearBotonGrande(
                "MODIFICAR ÍTEM",
                "Unidades o monto ($)",
                EstiloUI.COLOR_BOTON_PRIMARIO);

        JButton btnQuitarItem = EstiloUI.crearBotonGrande(
                "QUITAR [SUPR]",
                "Borra renglón",
                EstiloUI.COLOR_BOTON_ADVERTENCIA);

        JButton btnCancelarVenta = EstiloUI.crearBotonGrande(
                "VACIAR CARRITO",
                "Reinicia ticket",
                EstiloUI.COLOR_BOTON_PELIGRO);

        JButton btnVerUltimosTickets = EstiloUI.crearBotonGrande(
                "TICKETS [F4]",
                "Ventas por fecha",
                EstiloUI.COLOR_BOTON_NEUTRO);

        JButton btnCobrarQrDirecto = EstiloUI.crearBotonGrande(
                "QR MP [F8]",
                "Cobro con QR",
                new Color(0, 140, 205));

        JButton btnCobrarVenta = EstiloUI.crearBotonGrande(
                "COBRAR [F12]",
                "Finalizar venta",
                EstiloUI.COLOR_BOTON_EXITO);

        panelBotonesGrandes.add(btnCambiarCant);
        panelBotonesGrandes.add(btnQuitarItem);
        panelBotonesGrandes.add(btnCancelarVenta);
        panelBotonesGrandes.add(btnVerUltimosTickets);
        panelBotonesGrandes.add(btnCobrarQrDirecto);
        panelBotonesGrandes.add(btnCobrarVenta);

        panelSur.add(panelBotonesGrandes, BorderLayout.CENTER);
        add(panelSur, BorderLayout.SOUTH);

        // =====================================================================
        // EVENTOS DE CAJA RÁPIDA
        // =====================================================================
        txtCodigoBarras.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    procesarEscaneoOBusquedaActual();
                } else if (e.getKeyCode() == KeyEvent.VK_DOWN && tablaVenta.getRowCount() > 0) {
                    tablaVenta.requestFocusInWindow();
                    if (tablaVenta.getSelectedRow() < 0) {
                        tablaVenta.setRowSelectionInterval(tablaVenta.getRowCount() - 1, tablaVenta.getRowCount() - 1);
                    }
                }
            }
        });

        tablaVenta.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && tablaVenta.getSelectedRow() >= 0) {
                    cambiarCantidadOMontoSeleccionado();
                }
            }
        });

        tablaVenta.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int fila = tablaVenta.getSelectedRow();
                if (fila < 0) {
                    return;
                }
                if (e.getKeyCode() == KeyEvent.VK_DELETE) {
                    e.consume();
                    quitarRenglonSeleccionado();
                } else if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    e.consume();
                    cambiarCantidadOMontoSeleccionado();
                } else if (e.getKeyChar() == '+') {
                    e.consume();
                    ajustarUnidadesRapidoEnFila(fila, 1);
                } else if (e.getKeyChar() == '-') {
                    e.consume();
                    ajustarUnidadesRapidoEnFila(fila, -1);
                }
            }
        });

        btnAgregarManual.addActionListener(e -> procesarEscaneoOBusquedaActual());
        btnBuscarCatalogo.addActionListener(e -> seleccionarProductoDesdeLista(""));

        cmbMetodoPago.addActionListener(e -> {
            String medio = (String) cmbMetodoPago.getSelectedItem();
            boolean esFiado = "FIADO".equalsIgnoreCase(medio);
            panelClienteFiado.setVisible(esFiado);
            if (esFiado) {
                recargarComboClientesDeudores();
                lblTotalPagar.setForeground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
            } else if (medio != null && medio.contains("MERCADO PAGO")) {
                lblTotalPagar.setForeground(new Color(0, 119, 182));
            } else {
                lblTotalPagar.setForeground(EstiloUI.colorTextoExito());
            }
            panelTotales.revalidate();
            revalidate();
            repaint();
            enfocarCampoCodigoBarras();
        });

        btnNuevoClienteRapido.addActionListener(e -> crearClienteDeudorRapido());
        btnCambiarCant.addActionListener(e -> cambiarCantidadOMontoSeleccionado());
        btnQuitarItem.addActionListener(e -> quitarRenglonSeleccionado());
        btnCancelarVenta.addActionListener(e -> cancelarVentaActual());
        btnVerUltimosTickets.addActionListener(e -> mostrarHistorialTicketsPorFecha());
        btnCobrarQrDirecto.addActionListener(e -> {
            cmbMetodoPago.setSelectedItem("MERCADO PAGO QR");
            cobrarYFinalizar();
        });
        btnCobrarVenta.addActionListener(e -> cobrarYFinalizar());
    }

    private void configurarTablaCarritoAltaVisibilidad() {
        EstiloUI.configurarTabla(tablaVenta);
        tablaVenta.setRowHeight(38);
        tablaVenta.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        TableColumnModel cols = tablaVenta.getColumnModel();
        cols.getColumn(0).setPreferredWidth(48);
        cols.getColumn(0).setMaxWidth(60);
        cols.getColumn(1).setPreferredWidth(540);
        cols.getColumn(2).setPreferredWidth(145);
        cols.getColumn(3).setPreferredWidth(140);
        cols.getColumn(4).setPreferredWidth(155);

        final Font fuenteNombre = new Font("SansSerif", Font.BOLD, 17);
        final Font fuenteSecundaria = new Font("SansSerif", Font.PLAIN, 15);
        final Font fuenteSubtotal = new Font("SansSerif", Font.BOLD, 17);

        DefaultTableCellRenderer rendererCarrito = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                JLabel cell = (JLabel) super.getTableCellRendererComponent(
                        table, value, isSelected, hasFocus, row, column);
                cell.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));

                if (!isSelected) {
                    cell.setBackground((row % 2 == 0)
                            ? EstiloUI.colorTablaFondo()
                            : EstiloUI.colorTablaFilaAlterna());
                } else {
                    cell.setBackground(EstiloUI.colorTablaSeleccionFondo());
                }

                String textoCompleto = value != null ? value.toString() : "";
                if (column == 0) {
                    cell.setHorizontalAlignment(SwingConstants.CENTER);
                    cell.setFont(fuenteSecundaria);
                    cell.setForeground(isSelected ? EstiloUI.colorTablaSeleccionTexto() : EstiloUI.colorTextoSecundario());
                } else if (column == 1) {
                    cell.setHorizontalAlignment(SwingConstants.LEFT);
                    cell.setFont(fuenteNombre);
                    cell.setForeground(isSelected ? EstiloUI.colorTablaSeleccionTexto() : EstiloUI.colorTextoPrincipal());
                    cell.setToolTipText(textoCompleto);
                } else if (column == 2) {
                    cell.setHorizontalAlignment(SwingConstants.CENTER);
                    cell.setFont(new Font("SansSerif", Font.BOLD, 15));
                    cell.setForeground(isSelected ? EstiloUI.colorTablaSeleccionTexto() : EstiloUI.colorTextoInfo());
                } else if (column == 3) {
                    cell.setHorizontalAlignment(SwingConstants.RIGHT);
                    cell.setFont(fuenteSecundaria);
                    cell.setForeground(isSelected ? EstiloUI.colorTablaSeleccionTexto() : EstiloUI.colorTextoSecundario());
                } else {
                    cell.setHorizontalAlignment(SwingConstants.RIGHT);
                    cell.setFont(fuenteSubtotal);
                    cell.setForeground(isSelected ? EstiloUI.colorTablaSeleccionTexto() : EstiloUI.colorTextoExito());
                }
                return cell;
            }
        };

        for (int i = 0; i < cols.getColumnCount(); i++) {
            cols.getColumn(i).setCellRenderer(rendererCarrito);
        }
    }

    private void registrarAtajosGlobalesTeclado() {
        registerKeyboardAction(
                e -> seleccionarProductoDesdeLista(txtCodigoBarras.getText().trim()),
                KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        registerKeyboardAction(
                e -> mostrarHistorialTicketsPorFecha(),
                KeyStroke.getKeyStroke(KeyEvent.VK_F4, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        registerKeyboardAction(
                e -> {
                    cmbMetodoPago.setSelectedItem("MERCADO PAGO QR");
                    cobrarYFinalizar();
                },
                KeyStroke.getKeyStroke(KeyEvent.VK_F8, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        registerKeyboardAction(
                e -> cobrarYFinalizar(),
                KeyStroke.getKeyStroke(KeyEvent.VK_F12, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private void ajustarUnidadesRapidoEnFila(int fila, int delta) {
        List<DetalleVenta> detalles = controlador.getVentaEnCurso().getDetalles();
        if (fila < 0 || fila >= detalles.size()) {
            return;
        }
        DetalleVenta det = detalles.get(fila);
        if (det.esItemPorPeso()) {
            cambiarCantidadOMontoSeleccionado();
            return;
        }
        int nuevaCant = det.getCantidad() + delta;
        String rta = controlador.modificarRenglonVenta(fila, nuevaCant);
        lblEstadoEscaneo.setForeground(rta.startsWith("OK:") ? new Color(46, 125, 50) : EstiloUI.COLOR_BOTON_PELIGRO);
        lblEstadoEscaneo.setText(rta);
        actualizarVistaVenta();
        if (nuevaCant > 0 && fila < tablaVenta.getRowCount()) {
            tablaVenta.setRowSelectionInterval(fila, fila);
        } else {
            enfocarCampoCodigoBarras();
        }
    }

    public void enfocarCampoCodigoBarras() {
        SwingUtilities.invokeLater(() -> {
            if (txtCodigoBarras != null) {
                txtCodigoBarras.requestFocusInWindow();
            }
        });
    }

    public void alMostrarPanel() {
        recargarComboClientesDeudores();
        actualizarVistaVenta();
        if (controlador.getConfiguracionNegocio().isRequerirCajaAbierta()
                && controlador.obtenerTurnoCajaAbierto() == null) {
            int r = JOptionPane.showConfirmDialog(this,
                    "La caja se encuentra CERRADA y la configuración exige un turno abierto.\n"
                    + "¿Desea abrir el turno de caja ahora?",
                    "Caja Cerrada", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (r == JOptionPane.YES_OPTION && navegador != null) {
                navegador.mostrarVista(VentanaMenuPrincipal.VISTA_CAJA);
                return;
            }
        }
        enfocarCampoCodigoBarras();
    }

    private void recargarComboClientesDeudores() {
        cmbClienteDeudor.removeAllItems();
        List<ClienteDeudor> clientes = controlador.obtenerClientesConDeuda();
        for (int i = 0; i < clientes.size(); i++) {
            cmbClienteDeudor.addItem(clientes.get(i));
        }
    }

    private void crearClienteDeudorRapido() {
        JTextField txtNombre = new JTextField(18);
        JTextField txtDni = new JTextField(14);
        JTextField txtTel = new JTextField(14);
        JTextField txtDir = new JTextField(18);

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
                "Registrar Nuevo Cliente para Fiado",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (op == JOptionPane.OK_OPTION) {
            String rta = controlador.registrarNuevoClienteDeudor(
                    txtNombre.getText(), txtDni.getText(), txtTel.getText(), txtDir.getText());
            if (rta.startsWith("OK:")) {
                recargarComboClientesDeudores();
                String nomBuscado = txtNombre.getText().trim();
                for (int i = 0; i < cmbClienteDeudor.getItemCount(); i++) {
                    ClienteDeudor c = cmbClienteDeudor.getItemAt(i);
                    if (c.getNombreCompleto().equalsIgnoreCase(nomBuscado)) {
                        cmbClienteDeudor.setSelectedIndex(i);
                        break;
                    }
                }
                lblEstadoEscaneo.setForeground(new Color(46, 125, 50));
                lblEstadoEscaneo.setText(rta);
            } else {
                JOptionPane.showMessageDialog(this, rta, "Atención", JOptionPane.WARNING_MESSAGE);
            }
        }
        enfocarCampoCodigoBarras();
    }

    private void procesarEscaneoOBusquedaActual() {
        String entrada = txtCodigoBarras.getText().trim();
        if (entrada.isEmpty()) {
            enfocarCampoCodigoBarras();
            return;
        }

        Producto prod = controlador.buscarProductoPorCodigo(entrada);
        if (prod == null) {
            if (contieneLetras(entrada)) {
                txtCodigoBarras.setText("");
                seleccionarProductoDesdeLista(entrada);
                return;
            }
            Toolkit.getDefaultToolkit().beep();
            String msg = "Producto no registrado en catálogo. Use F2 o escriba el nombre para buscar.";
            lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);
            lblEstadoEscaneo.setText("ATENCIÓN: " + msg);
            txtCodigoBarras.selectAll();
            enfocarCampoCodigoBarras();
            return;
        }

        agregarProductoEncontradoAlCarrito(prod);
    }

    private boolean contieneLetras(String texto) {
        for (int i = 0; i < texto.length(); i++) {
            if (Character.isLetter(texto.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private void agregarProductoEncontradoAlCarrito(Producto prod) {
        String respuesta;
        if (prod.esProductoPesable()) {
            Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
            DialogoPesoKilo modalPesoPorMonto = new DialogoPesoKilo(ventanaPadre, prod, controlador);
            modalPesoPorMonto.setVisible(true);

            if (!modalPesoPorMonto.isConfirmado()) {
                lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_NEUTRO);
                lblEstadoEscaneo.setText("Ingreso de artículo pesable cancelado. Listo para seguir vendiendo.");
                txtCodigoBarras.setText("");
                enfocarCampoCodigoBarras();
                return;
            }
            respuesta = controlador.agregarProductoPesablePorMonto(
                    prod.getCodigoBarras(), modalPesoPorMonto.getMontoConfirmado());
        } else {
            int cantidad = ((Integer) spnCantidad.getValue()).intValue();
            respuesta = controlador.escanearProductoEnVenta(prod.getCodigoBarras(), cantidad);
        }

        if (respuesta != null && respuesta.startsWith("OK:")) {
            lblEstadoEscaneo.setForeground(new Color(46, 125, 50));
            lblEstadoEscaneo.setText(respuesta);
            txtCodigoBarras.setText("");
            spnCantidad.setValue(Integer.valueOf(1));
            actualizarVistaVenta();
        } else {
            Toolkit.getDefaultToolkit().beep();
            String msgError = (respuesta != null && !respuesta.trim().isEmpty())
                    ? respuesta
                    : "ERROR: No se pudo agregar el producto.";
            lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);
            lblEstadoEscaneo.setText(msgError);
            JOptionPane.showMessageDialog(this, msgError, "Stock o Validación", JOptionPane.WARNING_MESSAGE);
            txtCodigoBarras.setText("");
        }
        enfocarCampoCodigoBarras();
    }

    private void seleccionarProductoDesdeLista(String filtroInicial) {
        final List<Producto> catalogo = controlador.obtenerCatalogoProductos();
        if (catalogo.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "El catálogo está vacío. Primero registre productos en 'Subir y Gestionar Productos'.");
            enfocarCampoCodigoBarras();
            return;
        }

        Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
        final JDialog dialogo = new JDialog(
                ventanaPadre,
                "Búsqueda Rápida de Producto",
                JDialog.ModalityType.APPLICATION_MODAL
        );
        dialogo.setLayout(new BorderLayout(8, 8));
        dialogo.getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JPanel panelBuscador = new JPanel(new BorderLayout(10, 6));
        panelBuscador.setBackground(Color.WHITE);
        panelBuscador.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(10, 14, 0, 14),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        BorderFactory.createEmptyBorder(8, 12, 8, 12)
                )
        ));

        JLabel lblBuscar = new JLabel("Buscar producto:");
        lblBuscar.setFont(EstiloUI.FUENTE_SUBTITULO);
        lblBuscar.setForeground(EstiloUI.COLOR_ENCABEZADO);

        final JTextField txtBuscarCatalogo = new JTextField(filtroInicial != null ? filtroInicial : "");
        txtBuscarCatalogo.setFont(new Font("SansSerif", Font.BOLD, 17));

        panelBuscador.add(lblBuscar, BorderLayout.WEST);
        panelBuscador.add(txtBuscarCatalogo, BorderLayout.CENTER);
        dialogo.add(panelBuscador, BorderLayout.NORTH);

        // Tabla limpia SIN mostrar códigos de barras al cajero
        String[] columnasCatalogo = new String[] {
            "Nombre del Producto", "Categoría", "Precio ($)", "Stock Disponible"
        };
        final DefaultTableModel modeloCatalogo = new DefaultTableModel(columnasCatalogo, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        for (int i = 0; i < catalogo.size(); i++) {
            Producto p = catalogo.get(i);
            String unidadPrecio = p.esProductoPesable() ? " / Kg" : " c/u";
            modeloCatalogo.addRow(new Object[] {
                p.getNombre(),
                p.getCategoria(),
                String.format("$ %.2f%s", Double.valueOf(p.getPrecioUnitario()), unidadPrecio),
                p.getStockFormateado()
            });
        }

        final JTable tablaCatalogo = EstiloUI.crearTabla(modeloCatalogo);
        EstiloUI.configurarTabla(tablaCatalogo);
        tablaCatalogo.setRowHeight(34);
        tablaCatalogo.setFont(new Font("SansSerif", Font.BOLD, 15));
        tablaCatalogo.getColumnModel().getColumn(0).setPreferredWidth(390);
        tablaCatalogo.getColumnModel().getColumn(1).setPreferredWidth(140);
        tablaCatalogo.getColumnModel().getColumn(2).setPreferredWidth(135);
        tablaCatalogo.getColumnModel().getColumn(3).setPreferredWidth(120);
        tablaCatalogo.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        final TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(modeloCatalogo);
        tablaCatalogo.setRowSorter(sorter);

        JScrollPane scrollCatalogo = new JScrollPane(tablaCatalogo);
        scrollCatalogo.setPreferredSize(new Dimension(760, 320));
        scrollCatalogo.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(0, 14, 0, 14),
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(new Color(180, 190, 205), 1),
                        " Seleccione el producto (Enter o Doble Clic para agregar al carrito) ")
        ));
        dialogo.add(scrollCatalogo, BorderLayout.CENTER);

        JPanel panelBotones = new JPanel(new BorderLayout(10, 0));
        panelBotones.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelBotones.setBorder(BorderFactory.createEmptyBorder(4, 14, 10, 14));

        JLabel lblAyuda = new JLabel("Flecha Abajo / Arriba + Enter para cargar sin mouse");
        lblAyuda.setFont(new Font("SansSerif", Font.ITALIC, 13));
        lblAyuda.setForeground(Color.DARK_GRAY);

        JPanel panelAcciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        panelAcciones.setOpaque(false);

        JButton btnCancelar = new JButton("Cancelar [ESC]");
        btnCancelar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnCancelar.setFocusPainted(false);

        JButton btnSeleccionar = new JButton("Agregar a la Venta [ENTER]");
        btnSeleccionar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnSeleccionar.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnSeleccionar.setForeground(Color.WHITE);
        btnSeleccionar.setFocusPainted(false);

        panelAcciones.add(btnCancelar);
        panelAcciones.add(btnSeleccionar);
        panelBotones.add(lblAyuda, BorderLayout.CENTER);
        panelBotones.add(panelAcciones, BorderLayout.EAST);
        dialogo.add(panelBotones, BorderLayout.SOUTH);

        final Producto[] productoElegido = new Producto[1];

        Runnable confirmarSeleccion = () -> {
            int filaVista = tablaCatalogo.getSelectedRow();
            if (filaVista < 0 && tablaCatalogo.getRowCount() > 0) {
                filaVista = 0;
            }
            if (filaVista < 0) {
                return;
            }
            int filaModelo = tablaCatalogo.convertRowIndexToModel(filaVista);
            if (filaModelo >= 0 && filaModelo < catalogo.size()) {
                productoElegido[0] = catalogo.get(filaModelo);
            }
            dialogo.dispose();
        };

        Runnable aplicarFiltroCatalogo = () -> {
            String texto = txtBuscarCatalogo.getText().trim();
            if (texto.isEmpty()) {
                sorter.setRowFilter(null);
            } else {
                sorter.setRowFilter(RowFilter.regexFilter("(?i)" + Pattern.quote(texto), 0, 1));
            }
            if (tablaCatalogo.getRowCount() > 0) {
                tablaCatalogo.setRowSelectionInterval(0, 0);
            }
        };

        aplicarFiltroCatalogo.run();

        txtBuscarCatalogo.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { aplicarFiltroCatalogo.run(); }
            @Override public void removeUpdate(DocumentEvent e) { aplicarFiltroCatalogo.run(); }
            @Override public void changedUpdate(DocumentEvent e) { aplicarFiltroCatalogo.run(); }
        });

        txtBuscarCatalogo.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER && tablaCatalogo.getRowCount() > 0) {
                    confirmarSeleccion.run();
                } else if (e.getKeyCode() == KeyEvent.VK_DOWN && tablaCatalogo.getRowCount() > 0) {
                    tablaCatalogo.requestFocusInWindow();
                    int sel = tablaCatalogo.getSelectedRow();
                    int sig = Math.min(tablaCatalogo.getRowCount() - 1, Math.max(0, sel + 1));
                    tablaCatalogo.setRowSelectionInterval(sig, sig);
                }
            }
        });

        tablaCatalogo.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && tablaCatalogo.getSelectedRow() >= 0) {
                    confirmarSeleccion.run();
                }
            }
        });

        tablaCatalogo.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    e.consume();
                    confirmarSeleccion.run();
                }
            }
        });

        btnSeleccionar.addActionListener(e -> confirmarSeleccion.run());
        btnCancelar.addActionListener(e -> dialogo.dispose());

        dialogo.getRootPane().registerKeyboardAction(
                e -> dialogo.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );

        dialogo.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                SwingUtilities.invokeLater(() -> {
                    txtBuscarCatalogo.requestFocusInWindow();
                    txtBuscarCatalogo.setCaretPosition(txtBuscarCatalogo.getText().length());
                });
            }
        });

        EstiloUI.ajustarDialogoAPantalla(dialogo, this, 820, 500, 640, 380);
        dialogo.setVisible(true);

        if (productoElegido[0] != null) {
            agregarProductoEncontradoAlCarrito(productoElegido[0]);
        } else {
            enfocarCampoCodigoBarras();
        }
    }

    private void cambiarCantidadOMontoSeleccionado() {
        int fila = tablaVenta.getSelectedRow();
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Seleccione primero un producto en la tabla de la venta actual.");
            enfocarCampoCodigoBarras();
            return;
        }
        DetalleVenta det = controlador.getVentaEnCurso().getDetalles().get(fila);
        String prompt = det.esItemPorPeso()
                ? "Ingrese el nuevo MONTO EN PESOS ($) para '" + det.getNombreProducto() + "':"
                : "Ingrese la nueva cantidad de UNIDADES para '" + det.getNombreProducto() + "':";
        String valorInicial = det.esItemPorPeso()
                ? String.format("%.2f", Double.valueOf(det.getSubtotal())).replace(",", ".")
                : String.valueOf(det.getCantidad());

        String entrada = JOptionPane.showInputDialog(this, prompt, valorInicial);
        if (entrada != null && !entrada.trim().isEmpty()) {
            try {
                double nuevoValor = Double.parseDouble(entrada.trim().replace("$", "").replace(",", "."));
                String rta = controlador.modificarRenglonVenta(fila, nuevoValor);
                lblEstadoEscaneo.setForeground(rta.startsWith("OK:") ? new Color(46, 125, 50) : EstiloUI.COLOR_BOTON_PELIGRO);
                lblEstadoEscaneo.setText(rta);
                actualizarVistaVenta();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Ingrese un valor numérico válido.");
            }
        }
        enfocarCampoCodigoBarras();
    }

    private void quitarRenglonSeleccionado() {
        int fila = tablaVenta.getSelectedRow();
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Seleccione primero en la tabla el producto que desea quitar.");
            enfocarCampoCodigoBarras();
            return;
        }
        controlador.quitarRenglonDeVenta(fila);
        lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_NEUTRO);
        lblEstadoEscaneo.setText("Producto quitado del ticket actual.");
        actualizarVistaVenta();
        enfocarCampoCodigoBarras();
    }

    private void cancelarVentaActual() {
        if (controlador.getVentaEnCurso().getDetalles().isEmpty()) {
            enfocarCampoCodigoBarras();
            return;
        }
        int confirmar = JOptionPane.showConfirmDialog(
                this,
                "¿Desea vaciar todos los productos cargados en este carrito?",
                "Confirmar Vaciar Carrito",
                JOptionPane.YES_NO_OPTION);
        if (confirmar == JOptionPane.YES_OPTION) {
            controlador.iniciarNuevaVenta();
            lblEstadoEscaneo.setForeground(new Color(25, 118, 210));
            lblEstadoEscaneo.setText("Carrito vaciado. Listo para una nueva venta.");
            actualizarVistaVenta();
        }
        enfocarCampoCodigoBarras();
    }

    private void cobrarYFinalizar() {
        Venta actual = controlador.getVentaEnCurso();
        if (actual.getDetalles().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Agregue al menos un producto antes de cobrar.");
            enfocarCampoCodigoBarras();
            return;
        }

        if (controlador.getConfiguracionNegocio().isRequerirCajaAbierta()
                && controlador.obtenerTurnoCajaAbierto() == null) {
            int r = JOptionPane.showConfirmDialog(this,
                    "No hay un turno de caja abierto.\n¿Desea abrir la caja antes de cobrar?",
                    "Apertura de Caja Requerida", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (r == JOptionPane.YES_OPTION && navegador != null) {
                navegador.mostrarVista(VentanaMenuPrincipal.VISTA_CAJA);
            }
            return;
        }

        actual.recalcularTotales();
        Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
        String medioPago = (String) cmbMetodoPago.getSelectedItem();
        Integer idClienteSeleccionado = null;
        List<PagoVenta> pagosMixtos = null;
        BigDecimal montoRecibidoEfectivo = null;

        if ("EFECTIVO".equalsIgnoreCase(medioPago)) {
            DialogoCobroEfectivo dlgEfectivo = new DialogoCobroEfectivo(
                    ventanaPadre,
                    actual.getMontoTotalDecimal(),
                    controlador.obtenerEfectivoEsperadoEnCajaAbierta());
            dlgEfectivo.setVisible(true);
            if (!dlgEfectivo.isConfirmado()) {
                enfocarCampoCodigoBarras();
                return;
            }
            montoRecibidoEfectivo = dlgEfectivo.getMontoRecibido();
        } else if ("PAGO MIXTO".equalsIgnoreCase(medioPago)) {
            DialogoPagoMixto dlgMixto = new DialogoPagoMixto(
                    ventanaPadre, actual.getMontoTotalDecimal(), controlador.obtenerClientesConDeuda());
            dlgMixto.setVisible(true);
            if (!dlgMixto.isConfirmado()) {
                enfocarCampoCodigoBarras();
                return;
            }
            pagosMixtos = dlgMixto.getTramos();
            idClienteSeleccionado = dlgMixto.getIdClienteFiadoSeleccionado();
            montoRecibidoEfectivo = dlgMixto.getMontoRecibidoEfectivo();

            BigDecimal montoQrTramo = dlgMixto.getTotalMercadoPagoQr();
            if (montoQrTramo.compareTo(BigDecimal.ZERO) > 0) {
                String refExterna = controlador.generarReferenciaExternaMP();
                DialogoCobroQR dialogoQR = new DialogoCobroQR(
                        ventanaPadre, controlador, refExterna, montoQrTramo.doubleValue());
                dialogoQR.setVisible(true);
                if (!dialogoQR.isCobroAprobado()) {
                    lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
                    lblEstadoEscaneo.setText("Cobro QR parcial cancelado. El carrito sigue intacto.");
                    enfocarCampoCodigoBarras();
                    return;
                }
                actual.setReferenciaExternaMP(refExterna);
                for (PagoVenta pv : pagosMixtos) {
                    if (pv.getMetodoPago().toUpperCase().contains("MERCADO PAGO")) {
                        pv.setReferenciaMp(refExterna);
                    }
                }
            }
            medioPago = "MIXTO";
        } else if ("FIADO".equalsIgnoreCase(medioPago)) {
            ClienteDeudor cli = (ClienteDeudor) cmbClienteDeudor.getSelectedItem();
            if (cli == null) {
                int rta = JOptionPane.showConfirmDialog(this,
                        "Para registrar una venta al FIADO debe asociarla a un Cliente.\n"
                        + "¿Desea dar de alta un nuevo cliente ahora mismo?",
                        "Cliente Requerido para Fiado",
                        JOptionPane.YES_NO_OPTION);
                if (rta == JOptionPane.YES_OPTION) {
                    crearClienteDeudorRapido();
                    cli = (ClienteDeudor) cmbClienteDeudor.getSelectedItem();
                }
                if (cli == null) {
                    enfocarCampoCodigoBarras();
                    return;
                }
            }
            idClienteSeleccionado = Integer.valueOf(cli.getIdCliente());
        } else if (medioPago != null && medioPago.contains("MERCADO PAGO")) {
            String refExterna = controlador.generarReferenciaExternaMP();

            DialogoCobroQR dialogoQR = new DialogoCobroQR(
                    ventanaPadre, controlador, refExterna, actual.getMontoTotal());
            dialogoQR.setVisible(true);

            if (!dialogoQR.isCobroAprobado()) {
                lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
                lblEstadoEscaneo.setText("Cobro con QR de Mercado Pago cancelado o no completado. El carrito sigue intacto.");
                enfocarCampoCodigoBarras();
                return;
            }

            ResultadoCobroMP resMP = dialogoQR.getResultadoFinal();
            String detalleAprobacion = (resMP != null && !resMP.getMensajeDetalle().isEmpty())
                    ? resMP.getMensajeDetalle()
                    : ("Referencia: " + refExterna);

            JOptionPane.showMessageDialog(
                    this,
                    "¡Cobro Aprobado!\n\n"
                    + "Pago acreditado por $ " + String.format("%.2f", Double.valueOf(actual.getMontoTotal())) + "\n"
                    + detalleAprobacion,
                    "Cobro QR Acreditado",
                    JOptionPane.INFORMATION_MESSAGE
            );

            medioPago = "MERCADO PAGO QR";
        }

        Venta cerrada = controlador.confirmarYFinalizarVenta(
                medioPago, idClienteSeleccionado, pagosMixtos, montoRecibidoEfectivo);
        if (cerrada != null) {
            mostrarComprobanteTicket(cerrada);
            if ("FIADO".equalsIgnoreCase(medioPago) || "MIXTO".equalsIgnoreCase(medioPago)) {
                cmbMetodoPago.setSelectedItem("EFECTIVO");
            }
            lblEstadoEscaneo.setForeground(new Color(46, 125, 50));
            String infoVuelto = cerrada.getVueltoDecimal().compareTo(BigDecimal.ZERO) > 0
                    ? String.format(" | Vuelto: $ %.2f", Double.valueOf(cerrada.getVuelto()))
                    : "";
            lblEstadoEscaneo.setText("Último Ticket N° " + cerrada.getIdVenta() + " (" + cerrada.getMetodoPago()
                    + ") registrado por $" + String.format("%.2f", Double.valueOf(cerrada.getMontoTotal()))
                    + infoVuelto + ".");
            recargarComboClientesDeudores();
            actualizarVistaVenta();
        } else {
            JOptionPane.showMessageDialog(this,
                    "No se pudo completar la venta (Rollback ejecutado). Verifique el stock disponible.",
                    "Error Transaccional SQL", JOptionPane.ERROR_MESSAGE);
        }
        enfocarCampoCodigoBarras();
    }

    private void mostrarComprobanteTicket(Venta cerrada) {
        String textoTicket = controlador.formatearTicketVenta(cerrada);
        JTextArea areaTicket = EstiloUI.crearAreaTextoPunteado(textoTicket, 20, 50);
        areaTicket.setEditable(false);
        areaTicket.setFont(new Font("Monospaced", Font.BOLD, 13));

        Object[] opciones = new Object[] { "Imprimir Ticket / PDF", "Cerrar" };
        int rta = JOptionPane.showOptionDialog(
                this,
                new JScrollPane(areaTicket),
                "Ticket N° " + cerrada.getIdVenta() + " (" + cerrada.getMetodoPago() + ")",
                JOptionPane.DEFAULT_OPTION,
                JOptionPane.INFORMATION_MESSAGE,
                null,
                opciones,
                opciones[1]);
        if (rta == 0) {
            try {
                controlador.imprimirComprobante(textoTicket, "Ticket #" + cerrada.getIdVenta());
            } catch (PrinterException exPrint) {
                JOptionPane.showMessageDialog(this,
                        "No se pudo imprimir el ticket: " + exPrint.getMessage(),
                        "Error de Impresión", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    /**
     * Abre el buscador completo de Tickets por Fecha específica (sin límite de 20 registros),
     * con controles en 2 filas claras y tamaño adaptado a pantallas de 14 pulgadas.
     */
    private void mostrarHistorialTicketsPorFecha() {
        Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
        final JDialog dialogo = new JDialog(
                ventanaPadre,
                "Consulta Completa de Tickets por Fecha",
                JDialog.ModalityType.APPLICATION_MODAL
        );
        dialogo.setLayout(new BorderLayout(8, 8));
        dialogo.getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        // Barra superior en 2 filas para evitar colisión entre el combo de Medio y el Total del día
        JPanel panelControles = new JPanel(new GridLayout(2, 1, 0, 4));
        panelControles.setBackground(Color.WHITE);
        panelControles.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(8, 12, 0, 12),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        BorderFactory.createEmptyBorder(8, 12, 8, 12)
                )
        ));

        JPanel filaFechaYResumen = new JPanel(new BorderLayout(10, 0));
        filaFechaYResumen.setOpaque(false);

        JPanel panelNavegacionFecha = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        panelNavegacionFecha.setOpaque(false);

        JLabel lblFecha = new JLabel("Fecha:");
        lblFecha.setFont(EstiloUI.FUENTE_SUBTITULO);

        JButton btnDiaAnterior = new JButton("◀ Día Ant.");
        btnDiaAnterior.setFont(EstiloUI.FUENTE_ETIQUETA);

        final SpinnerDateModel dateModel = new SpinnerDateModel(new Date(), null, null, Calendar.DAY_OF_MONTH);
        final JSpinner spnFecha = new JSpinner(dateModel);
        JSpinner.DateEditor editorFecha = new JSpinner.DateEditor(spnFecha, "dd/MM/yyyy");
        spnFecha.setEditor(editorFecha);
        spnFecha.setFont(new Font("SansSerif", Font.BOLD, 16));
        spnFecha.setPreferredSize(new Dimension(130, 34));

        JButton btnDiaSiguiente = new JButton("Día Sig. ▶");
        btnDiaSiguiente.setFont(EstiloUI.FUENTE_ETIQUETA);

        JButton btnHoy = new JButton("Hoy");
        btnHoy.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnHoy.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnHoy.setForeground(Color.WHITE);
        btnHoy.setFocusPainted(false);

        panelNavegacionFecha.add(lblFecha);
        panelNavegacionFecha.add(btnDiaAnterior);
        panelNavegacionFecha.add(spnFecha);
        panelNavegacionFecha.add(btnDiaSiguiente);
        panelNavegacionFecha.add(btnHoy);

        final JLabel lblResumenDia = new JLabel("Tickets: 0  |  Total: $ 0.00", SwingConstants.RIGHT);
        lblResumenDia.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblResumenDia.setForeground(EstiloUI.colorTextoExito());

        filaFechaYResumen.add(panelNavegacionFecha, BorderLayout.WEST);
        filaFechaYResumen.add(lblResumenDia, BorderLayout.EAST);

        JPanel filaFiltroMedio = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filaFiltroMedio.setOpaque(false);
        JLabel lblMedioFiltro = new JLabel("Filtrar por Medio de Pago:");
        lblMedioFiltro.setFont(EstiloUI.FUENTE_ETIQUETA);
        final JComboBox<String> cmbFiltroMedio = new JComboBox<>(new String[] {
            "TODOS", "EFECTIVO", "MERCADO PAGO QR", "TARJETA DE DÉBITO/CREDITO", "TRANSFERENCIA", "MIXTO", "FIADO"
        });
        cmbFiltroMedio.setFont(new Font("SansSerif", Font.BOLD, 14));
        filaFiltroMedio.add(lblMedioFiltro);
        filaFiltroMedio.add(cmbFiltroMedio);

        panelControles.add(filaFechaYResumen);
        panelControles.add(filaFiltroMedio);
        dialogo.add(panelControles, BorderLayout.NORTH);

        // Tabla superior: Todos los tickets del día seleccionado (sin límite)
        String[] colsTickets = new String[] {
            "Ticket #", "Hora", "Ítems", "Medio de Pago", "Estado / Cliente", "Ref. Mercado Pago", "Monto Total ($)"
        };
        final DefaultTableModel modeloTicketsDia = new DefaultTableModel(colsTickets, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        final JTable tablaTicketsDia = EstiloUI.crearTabla(modeloTicketsDia);
        EstiloUI.configurarTabla(tablaTicketsDia);
        tablaTicketsDia.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tablaTicketsDia.getColumnModel().getColumn(0).setPreferredWidth(80);
        tablaTicketsDia.getColumnModel().getColumn(1).setPreferredWidth(90);
        tablaTicketsDia.getColumnModel().getColumn(2).setPreferredWidth(65);
        tablaTicketsDia.getColumnModel().getColumn(3).setPreferredWidth(165);
        tablaTicketsDia.getColumnModel().getColumn(4).setPreferredWidth(210);
        tablaTicketsDia.getColumnModel().getColumn(5).setPreferredWidth(155);
        tablaTicketsDia.getColumnModel().getColumn(6).setPreferredWidth(130);

        JScrollPane scrollTickets = new JScrollPane(tablaTicketsDia);
        scrollTickets.setPreferredSize(new Dimension(860, 210));
        scrollTickets.setBorder(BorderFactory.createTitledBorder(
                " 1. Todos los Tickets Registrados en la Fecha Seleccionada (Sin límite de cantidad) "));

        // Tabla inferior: Renglones del ticket marcado (sin códigos de barras)
        String[] colsDetalles = new String[] {
            "#", "Producto Vendido", "Cantidad / Peso", "Precio Base ($)", "Subtotal ($)"
        };
        final DefaultTableModel modeloDetallesTicket = new DefaultTableModel(colsDetalles, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        final JTable tablaDetallesTicket = EstiloUI.crearTabla(modeloDetallesTicket);
        EstiloUI.configurarTabla(tablaDetallesTicket);
        tablaDetallesTicket.setFont(new Font("SansSerif", Font.BOLD, 14));
        tablaDetallesTicket.getColumnModel().getColumn(0).setPreferredWidth(45);
        tablaDetallesTicket.getColumnModel().getColumn(1).setPreferredWidth(450);
        tablaDetallesTicket.getColumnModel().getColumn(2).setPreferredWidth(140);
        tablaDetallesTicket.getColumnModel().getColumn(3).setPreferredWidth(130);
        tablaDetallesTicket.getColumnModel().getColumn(4).setPreferredWidth(130);

        JScrollPane scrollDetalles = new JScrollPane(tablaDetallesTicket);
        scrollDetalles.setPreferredSize(new Dimension(860, 150));
        scrollDetalles.setBorder(BorderFactory.createTitledBorder(
                " 2. Productos incluidos en el Ticket Seleccionado "));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, scrollTickets, scrollDetalles);
        split.setResizeWeight(0.56);
        split.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
        dialogo.add(split, BorderLayout.CENTER);

        JPanel panelPie = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 6));
        panelPie.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JButton btnReimprimir = new JButton("Reimprimir Ticket / PDF");
        btnReimprimir.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnReimprimir.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnReimprimir.setForeground(Color.WHITE);

        JButton btnAnularTicket = new JButton("Anular Ticket (Devuelve Stock)");
        btnAnularTicket.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnAnularTicket.setBackground(EstiloUI.COLOR_BOTON_PELIGRO);
        btnAnularTicket.setForeground(Color.WHITE);

        JButton btnCerrar = new JButton("Cerrar [ESC]");
        btnCerrar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnCerrar.addActionListener(e -> dialogo.dispose());

        panelPie.add(btnReimprimir);
        panelPie.add(btnAnularTicket);
        panelPie.add(btnCerrar);
        dialogo.add(panelPie, BorderLayout.SOUTH);

        final List<Venta> ticketsFiltradosEnTabla = new ArrayList<>();

        Runnable cargarDetallesSeleccion = () -> {
            modeloDetallesTicket.setRowCount(0);
            int fila = tablaTicketsDia.getSelectedRow();
            if (fila < 0 || fila >= ticketsFiltradosEnTabla.size()) {
                return;
            }
            Venta v = ticketsFiltradosEnTabla.get(fila);
            List<DetalleVenta> dets = v.getDetalles();
            for (int i = 0; i < dets.size(); i++) {
                DetalleVenta d = dets.get(i);
                String cantInfo = d.esItemPorPeso()
                        ? String.format("%.3f Kg (%d gr)", Double.valueOf(d.getKilosVendidos()), Integer.valueOf(d.getGramosVendidos()))
                        : (d.getCantidad() + " u.");
                String precioTxt = d.esItemPorPeso()
                        ? String.format("$ %.2f /Kg", Double.valueOf(d.getPrecioUnitarioHistorico()))
                        : String.format("$ %.2f c/u", Double.valueOf(d.getPrecioUnitarioHistorico()));
                modeloDetallesTicket.addRow(new Object[] {
                    Integer.valueOf(i + 1),
                    d.getNombreProducto(),
                    cantInfo,
                    precioTxt,
                    String.format("$ %.2f", Double.valueOf(d.getSubtotal()))
                });
            }
        };

        Runnable consultarTicketsFecha = () -> {
            Date dateVal = dateModel.getDate();
            LocalDate fechaElegida = Instant.ofEpochMilli(dateVal.getTime())
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate();
            String filtroMedio = cmbFiltroMedio.getSelectedItem() != null
                    ? cmbFiltroMedio.getSelectedItem().toString()
                    : "TODOS";

            List<Venta> todasDelDia = controlador.obtenerVentasPorFecha(fechaElegida);
            ticketsFiltradosEnTabla.clear();
            modeloTicketsDia.setRowCount(0);
            modeloDetallesTicket.setRowCount(0);

            BigDecimal sumaDia = MonedaUtil.CERO_MONEDA;
            int validosDia = 0;
            for (int i = 0; i < todasDelDia.size(); i++) {
                Venta v = todasDelDia.get(i);
                if (!"TODOS".equalsIgnoreCase(filtroMedio)
                        && !filtroMedio.equalsIgnoreCase(v.getMetodoPago())) {
                    continue;
                }
                ticketsFiltradosEnTabla.add(v);
                if (!v.estaAnulada()) {
                    sumaDia = sumaDia.add(v.getMontoTotalDecimal());
                    validosDia++;
                }

                String horaTxt = v.getFechaHora() != null
                        ? v.getFechaHora().toLocalDateTime().format(FMT_SOLO_HORA)
                        : "";
                String estadoCliente = v.estaAnulada()
                        ? ("ANULADA (" + v.getMotivoAnulacion() + ")")
                        : v.getEstadoPago();
                if (!v.estaAnulada() && v.getNombreCliente() != null && !v.getNombreCliente().isEmpty()) {
                    estadoCliente = v.getNombreCliente() + " (" + v.getEstadoPago() + ")";
                }
                modeloTicketsDia.addRow(new Object[] {
                    "#" + v.getIdVenta(),
                    horaTxt,
                    Integer.valueOf(v.getCantidadItems()),
                    v.getMetodoPago(),
                    estadoCliente,
                    v.getReferenciaExternaMP(),
                    String.format("$ %.2f", Double.valueOf(v.getMontoTotal()))
                });
            }

            lblResumenDia.setText(String.format(
                    "Fecha %s: %d válido(s) de %d  |  Total: $ %.2f",
                    fechaElegida.format(FMT_SOLO_FECHA),
                    Integer.valueOf(validosDia),
                    Integer.valueOf(ticketsFiltradosEnTabla.size()),
                    Double.valueOf(sumaDia.doubleValue())));

            if (!ticketsFiltradosEnTabla.isEmpty()) {
                tablaTicketsDia.setRowSelectionInterval(0, 0);
                cargarDetallesSeleccion.run();
            }
        };

        tablaTicketsDia.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                cargarDetallesSeleccion.run();
            }
        });

        spnFecha.addChangeListener(e -> consultarTicketsFecha.run());
        cmbFiltroMedio.addActionListener(e -> consultarTicketsFecha.run());

        btnDiaAnterior.addActionListener(e -> {
            LocalDate actual = Instant.ofEpochMilli(dateModel.getDate().getTime())
                    .atZone(ZoneId.systemDefault()).toLocalDate().minusDays(1);
            dateModel.setValue(Date.from(actual.atStartOfDay(ZoneId.systemDefault()).toInstant()));
        });

        btnDiaSiguiente.addActionListener(e -> {
            LocalDate actual = Instant.ofEpochMilli(dateModel.getDate().getTime())
                    .atZone(ZoneId.systemDefault()).toLocalDate().plusDays(1);
            dateModel.setValue(Date.from(actual.atStartOfDay(ZoneId.systemDefault()).toInstant()));
        });

        btnHoy.addActionListener(e -> dateModel.setValue(new Date()));

        btnReimprimir.addActionListener(e -> {
            int fila = tablaTicketsDia.getSelectedRow();
            if (fila < 0 || fila >= ticketsFiltradosEnTabla.size()) {
                JOptionPane.showMessageDialog(dialogo, "Seleccione primero un ticket.");
                return;
            }
            mostrarComprobanteTicket(ticketsFiltradosEnTabla.get(fila));
        });

        btnAnularTicket.addActionListener(e -> {
            int fila = tablaTicketsDia.getSelectedRow();
            if (fila < 0 || fila >= ticketsFiltradosEnTabla.size()) {
                JOptionPane.showMessageDialog(dialogo, "Seleccione primero el ticket que desea anular.");
                return;
            }
            Venta vSel = ticketsFiltradosEnTabla.get(fila);
            if (vSel.estaAnulada()) {
                JOptionPane.showMessageDialog(dialogo, "El ticket #" + vSel.getIdVenta() + " ya se encuentra ANULADO.");
                return;
            }

            String autorizador = controlador.getUsuarioActual() != null
                    ? controlador.getUsuarioActual().getUsername()
                    : "";
            if (!controlador.esAdminActual()) {
                JTextField txtAdmin = new JTextField(14);
                JPasswordField pfAdmin = new JPasswordField(14);
                JPanel pAuth = new JPanel(new GridLayout(0, 1, 4, 4));
                pAuth.add(new JLabel("Se requiere autorización de un Administrador para anular tickets:"));
                pAuth.add(new JLabel("Usuario ADMIN:"));
                pAuth.add(txtAdmin);
                pAuth.add(new JLabel("Contraseña:"));
                pAuth.add(pfAdmin);
                int okAuth = JOptionPane.showConfirmDialog(dialogo, pAuth, "Autorización ADMIN", JOptionPane.OK_CANCEL_OPTION);
                if (okAuth != JOptionPane.OK_OPTION) {
                    return;
                }
                char[] passArr = pfAdmin.getPassword();
                try {
                    Usuario adminOk = controlador.verificarCredencialesAdmin(txtAdmin.getText().trim(), passArr);
                    if (adminOk == null) {
                        JOptionPane.showMessageDialog(dialogo, "Credenciales de Administrador inválidas.",
                                "Acceso Denegado", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    autorizador = adminOk.getUsername();
                } finally {
                    Arrays.fill(passArr, '\0');
                }
            }

            String motivo = JOptionPane.showInputDialog(dialogo,
                    "Ingrese el motivo de anulación del Ticket #" + vSel.getIdVenta()
                            + " ($ " + String.format("%.2f", Double.valueOf(vSel.getMontoTotal())) + ")\n"
                            + "(Se reintegrará automáticamente el stock de sus productos):",
                    "Anular Ticket #" + vSel.getIdVenta(),
                    JOptionPane.WARNING_MESSAGE);
            if (motivo == null) {
                return;
            }
            String rta = controlador.anularTicketVenta(vSel.getIdVenta(), motivo, autorizador);
            JOptionPane.showMessageDialog(dialogo, rta);
            if (rta.startsWith("OK:")) {
                consultarTicketsFecha.run();
            }
        });

        dialogo.getRootPane().registerKeyboardAction(
                e -> dialogo.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );

        consultarTicketsFecha.run();
        EstiloUI.ajustarDialogoAPantalla(dialogo, this, 960, 580, 740, 440);
        dialogo.setVisible(true);
        enfocarCampoCodigoBarras();
    }

    private void actualizarVistaVenta() {
        modeloTabla.setRowCount(0);
        Venta actual = controlador.getVentaEnCurso();
        List<DetalleVenta> items = actual.getDetalles();

        for (int i = 0; i < items.size(); i++) {
            DetalleVenta d = items.get(i);
            String cantOPeso;
            String precioBaseTxt;
            String descripcionArticulo = d.getNombreProducto();

            if (d.esItemPorPeso()) {
                cantOPeso = String.format("%.3f Kg (%d gr)",
                        Double.valueOf(d.getKilosVendidos()), Integer.valueOf(d.getGramosVendidos()));
                precioBaseTxt = String.format("$ %.2f / Kg", Double.valueOf(d.getPrecioUnitarioHistorico()));
            } else {
                cantOPeso = d.getCantidad() + " u.";
                precioBaseTxt = String.format("$ %.2f c/u", Double.valueOf(d.getPrecioUnitarioHistorico()));
                if (d.tieneDescuentoAplicado()) {
                    descripcionArticulo = String.format("%s  [Promo -%.0f%%: -$ %.2f]",
                            d.getNombreProducto(),
                            Double.valueOf(d.getPorcentajeDescuento()),
                            Double.valueOf(d.getMontoDescuento()));
                }
            }

            modeloTabla.addRow(new Object[] {
                Integer.valueOf(i + 1),
                descripcionArticulo,
                cantOPeso,
                precioBaseTxt,
                String.format("$ %.2f", Double.valueOf(d.getSubtotal()))
            });
        }

        lblCantidadUnidades.setText("Renglones: " + items.size() + " (" + actual.getCantidadItems() + " ítems)");
        lblTotalPagar.setText(String.format("TOTAL: $ %.2f", Double.valueOf(actual.getMontoTotal())));
    }
}
