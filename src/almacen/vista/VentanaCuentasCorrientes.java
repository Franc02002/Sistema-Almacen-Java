package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.DetalleVenta;
import almacen.modelo.PagoDeuda;
import almacen.modelo.Venta;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Vista dedicada a la Gestión de Cuentas Corrientes / Deudores ("Fiado") y Pagos Parciales.
 * - Lista el total de la deuda acumulada (suma de saldos pendientes de tickets) por persona.
 * - Muestra el desglose de tickets pendientes del cliente seleccionado y permite ver sus productos.
 * - Permite registrar pagos monetarios parciales o totales, descontando transaccionalmente
 *   el monto entregado y manteniendo pendiente el saldo restante.
 */
public class VentanaCuentasCorrientes extends JPanel {

    private ControladorAlmacen controlador;
    private VentanaMenuPrincipal navegador;

    private JLabel lblDeudaGlobalAlmacen;
    private JTable tablaClientes;
    private DefaultTableModel modeloClientes;
    private List<ClienteDeudor> listaClientesActual;

    private JLabel lblClienteSeleccionado;
    private JLabel lblDeudaClienteSeleccionado;
    private JTable tablaTicketsPendientes;
    private DefaultTableModel modeloTicketsPendientes;
    private List<Venta> ticketsPendientesClienteActual;

    private JTable tablaHistorialPagos;
    private DefaultTableModel modeloHistorialPagos;

    private JTextField txtMontoPago;
    private JComboBox<String> cmbMedioPagoDeuda;
    private JTextField txtObservacionPago;

    public VentanaCuentasCorrientes(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        configurarPanel();
        inicializarComponentes();
        alMostrarPanel();
    }

    private void configurarPanel() {
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(12, 12));
    }

    private void inicializarComponentes() {
        // 1. Barra de Encabezado con Botón "Volver atrás" y KPI de Deuda Global
        lblDeudaGlobalAlmacen = new JLabel("TOTAL EN LA CALLE (FIADO): $ 0.00");
        lblDeudaGlobalAlmacen.setFont(new Font("SansSerif", Font.BOLD, 18));
        lblDeudaGlobalAlmacen.setForeground(new Color(255, 213, 79));

        JPanel panelNorte = new JPanel(new BorderLayout());
        panelNorte.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(10, 16, 4, 16));

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "FIADOS",
                new ActionListener() {
                    @Override
                    public void actionPerformed(ActionEvent e) {
                        if (navegador != null) {
                            navegador.volverAtras();
                        }
                    }
                },
                lblDeudaGlobalAlmacen
        );
        panelNorte.add(banner, BorderLayout.CENTER);
        add(panelNorte, BorderLayout.NORTH);

        // 2. Cuerpo Principal dividido en 2 columnas:
        //    Izquierda: Listado de Clientes y Deuda Total por Persona + Alta de Cliente
        //    Derecha  : Tickets Pendientes del Cliente + Registro de Pago Parcial + Historial de Entregas
        JPanel panelCuerpo = new JPanel(new GridLayout(1, 2, 14, 0));
        panelCuerpo.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelCuerpo.setBorder(BorderFactory.createEmptyBorder(4, 16, 16, 16));

        // ================= COLUMNA IZQUIERDA: CLIENTES Y DEUDA TOTAL =================
        JPanel panelIzq = new JPanel(new BorderLayout(10, 10));
        panelIzq.setBackground(Color.WHITE);
        panelIzq.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        " 1. Clientes / Deudores y Total Adeudado por Persona "),
                BorderFactory.createEmptyBorder(8, 10, 10, 10)
        ));

        JPanel barraAccionesClientes = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        barraAccionesClientes.setOpaque(false);

        JButton btnNuevoCliente = EstiloUI.crearBotonGrande(
                "+ NUEVO CLIENTE / DEUDOR",
                "Registrar persona para cuenta corriente",
                EstiloUI.COLOR_BOTON_PRIMARIO);
        btnNuevoCliente.setPreferredSize(new Dimension(255, 58));

        JButton btnRefrescarClientes = EstiloUI.crearBotonGrande(
                "ACTUALIZAR SALDOS",
                "Recalcular deudas desde SQL",
                EstiloUI.COLOR_BOTON_NEUTRO);
        btnRefrescarClientes.setPreferredSize(new Dimension(215, 58));

        barraAccionesClientes.add(btnNuevoCliente);
        barraAccionesClientes.add(btnRefrescarClientes);
        panelIzq.add(barraAccionesClientes, BorderLayout.NORTH);

        String[] colsClientes = new String[] {
            "ID", "Nombre del Cliente", "DNI", "Teléfono", "Tickets Impagos", "DEUDA TOTAL ($)"
        };
        modeloClientes = new DefaultTableModel(colsClientes, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaClientes = new JTable(modeloClientes);
        EstiloUI.configurarTabla(tablaClientes);
        panelIzq.add(new JScrollPane(tablaClientes), BorderLayout.CENTER);

        JLabel lblAyudaIzq = new JLabel("Seleccione un cliente en la tabla para ver sus tickets pendientes y registrar pagos parciales.");
        lblAyudaIzq.setFont(new Font("SansSerif", Font.ITALIC, 14));
        lblAyudaIzq.setForeground(Color.DARK_GRAY);
        panelIzq.add(lblAyudaIzq, BorderLayout.SOUTH);

        // ================= COLUMNA DERECHA: DETALLE DE CUENTA Y PAGOS PARCIALES =================
        JPanel panelDer = new JPanel(new BorderLayout(10, 10));
        panelDer.setBackground(Color.WHITE);
        panelDer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_EXITO, 2),
                        " 2. Estado de Cuenta del Cliente y Registro de Pagos Parciales "),
                BorderFactory.createEmptyBorder(8, 10, 10, 10)
        ));

        // Cabecera del cliente seleccionado
        JPanel cardCliente = new JPanel(new BorderLayout(8, 4));
        cardCliente.setBackground(new Color(255, 243, 224));
        cardCliente.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_ADVERTENCIA, 2),
                BorderFactory.createEmptyBorder(8, 14, 8, 14)
        ));

        lblClienteSeleccionado = new JLabel("Cliente seleccionado: (Ninguno)");
        lblClienteSeleccionado.setFont(EstiloUI.FUENTE_SUBTITULO);
        lblDeudaClienteSeleccionado = new JLabel("DEUDA PENDIENTE: $ 0.00");
        lblDeudaClienteSeleccionado.setFont(new Font("SansSerif", Font.BOLD, 22));
        lblDeudaClienteSeleccionado.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);

        cardCliente.add(lblClienteSeleccionado, BorderLayout.WEST);
        cardCliente.add(lblDeudaClienteSeleccionado, BorderLayout.EAST);
        panelDer.add(cardCliente, BorderLayout.NORTH);

        // Tablas centrales derechas: Tickets Pendientes arriba e Historial de Pagos abajo
        JPanel panelTablasDer = new JPanel(new GridLayout(2, 1, 0, 10));
        panelTablasDer.setOpaque(false);

        // Tabla de Tickets Pendientes
        JPanel panelTickets = new JPanel(new BorderLayout(4, 4));
        panelTickets.setOpaque(false);
        panelTickets.setBorder(BorderFactory.createTitledBorder(" Tickets Pendientes de Pago (Se descuentan del más antiguo al más nuevo) "));

        String[] colsTickets = new String[] {
            "N° Ticket", "Fecha y Hora", "Total Original ($)", "SALDO PENDIENTE ($)", "Estado"
        };
        modeloTicketsPendientes = new DefaultTableModel(colsTickets, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaTicketsPendientes = new JTable(modeloTicketsPendientes);
        EstiloUI.configurarTabla(tablaTicketsPendientes);
        panelTickets.add(new JScrollPane(tablaTicketsPendientes), BorderLayout.CENTER);

        JButton btnVerProductosTicket = new JButton("Ver Productos del Ticket Seleccionado");
        btnVerProductosTicket.setFont(new Font("SansSerif", Font.BOLD, 13));
        panelTickets.add(btnVerProductosTicket, BorderLayout.SOUTH);

        // Tabla de Historial de Pagos Parciales
        JPanel panelPagos = new JPanel(new BorderLayout(4, 4));
        panelPagos.setOpaque(false);
        panelPagos.setBorder(BorderFactory.createTitledBorder(" Historial de Pagos Parciales y Cancelaciones Realizadas "));

        String[] colsPagos = new String[] {
            "Recibo #", "Fecha", "Monto Entregado ($)", "Deuda Ant. ($)", "Saldo Restante ($)", "Imputación"
        };
        modeloHistorialPagos = new DefaultTableModel(colsPagos, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaHistorialPagos = new JTable(modeloHistorialPagos);
        EstiloUI.configurarTabla(tablaHistorialPagos);
        panelPagos.add(new JScrollPane(tablaHistorialPagos), BorderLayout.CENTER);

        panelTablasDer.add(panelTickets);
        panelTablasDer.add(panelPagos);
        panelDer.add(panelTablasDer, BorderLayout.CENTER);

        // Formulario inferior de Registro de Pago Parcial o Total
        JPanel panelRegistrarPago = new JPanel(new BorderLayout(8, 8));
        panelRegistrarPago.setBackground(new Color(232, 245, 233));
        panelRegistrarPago.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_EXITO, 2),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));

        JPanel filaInputsPago = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        filaInputsPago.setOpaque(false);

        JLabel lblMonto = new JLabel("Monto a Pagar ($):");
        lblMonto.setFont(EstiloUI.FUENTE_SUBTITULO);
        txtMontoPago = new JTextField("0.00", 8);
        txtMontoPago.setFont(new Font("Monospaced", Font.BOLD, 18));

        JButton btnCargarTotalDeuda = new JButton("Cargar Total Deuda");
        btnCargarTotalDeuda.setFont(new Font("SansSerif", Font.BOLD, 13));

        JLabel lblMedio = new JLabel("Medio:");
        lblMedio.setFont(EstiloUI.FUENTE_ETIQUETA);
        cmbMedioPagoDeuda = new JComboBox<String>(new String[] {
            "EFECTIVO", "TRANSFERENCIA / QR", "TARJETA DE DÉBITO"
        });
        cmbMedioPagoDeuda.setFont(new Font("SansSerif", Font.BOLD, 14));

        JLabel lblObs = new JLabel("Nota:");
        lblObs.setFont(EstiloUI.FUENTE_ETIQUETA);
        txtObservacionPago = new JTextField("Entrega a cuenta", 11);
        txtObservacionPago.setFont(EstiloUI.FUENTE_CAMPO);

        filaInputsPago.add(lblMonto);
        filaInputsPago.add(txtMontoPago);
        filaInputsPago.add(btnCargarTotalDeuda);
        filaInputsPago.add(lblMedio);
        filaInputsPago.add(cmbMedioPagoDeuda);
        filaInputsPago.add(lblObs);
        filaInputsPago.add(txtObservacionPago);

        JButton btnConfirmarPagoDeuda = EstiloUI.crearBotonGrande(
                "REGISTRAR PAGO PARCIAL O TOTAL",
                "Descuenta el monto entregado de la deuda y mantiene pendiente el saldo restante",
                EstiloUI.COLOR_BOTON_EXITO);
        btnConfirmarPagoDeuda.setPreferredSize(new Dimension(480, 62));

        panelRegistrarPago.add(filaInputsPago, BorderLayout.NORTH);
        panelRegistrarPago.add(btnConfirmarPagoDeuda, BorderLayout.CENTER);
        panelDer.add(panelRegistrarPago, BorderLayout.SOUTH);

        panelCuerpo.add(panelIzq);
        panelCuerpo.add(panelDer);
        add(panelCuerpo, BorderLayout.CENTER);

        // ================= EVENTOS =================
        tablaClientes.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                cargarDetalleClienteSeleccionado();
            }
        });

        btnNuevoCliente.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                mostrarDialogoAltaCliente();
            }
        });

        btnRefrescarClientes.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                alMostrarPanel();
            }
        });

        btnVerProductosTicket.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                verProductosDeTicketPendiente();
            }
        });

        btnCargarTotalDeuda.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                ClienteDeudor cli = obtenerClienteSeleccionadoEnTabla();
                if (cli != null && cli.getDeudaTotalActual() > 0) {
                    txtMontoPago.setText(String.format("%.2f", cli.getDeudaTotalActual()).replace(",", "."));
                    txtObservacionPago.setText("Cancelación total de deuda");
                }
            }
        });

        btnConfirmarPagoDeuda.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                procesarPagoParcialCliente();
            }
        });
    }

    public void alMostrarPanel() {
        ClienteDeudor previo = obtenerClienteSeleccionadoEnTabla();
        int idPrevio = previo != null ? previo.getIdCliente() : -1;

        listaClientesActual = controlador.obtenerClientesConDeuda();
        modeloClientes.setRowCount(0);

        int indiceASeleccionar = -1;
        for (int i = 0; i < listaClientesActual.size(); i++) {
            ClienteDeudor c = listaClientesActual.get(i);
            if (c.getIdCliente() == idPrevio) {
                indiceASeleccionar = i;
            }
            modeloClientes.addRow(new Object[] {
                Integer.valueOf(c.getIdCliente()),
                c.getNombreCompleto(),
                c.getDocumentoDni(),
                c.getTelefono(),
                Integer.valueOf(c.getCantidadTicketsPendientes()),
                String.format("$ %.2f", c.getDeudaTotalActual())
            });
        }

        double totalCalle = controlador.obtenerTotalFiadoPendiente();
        lblDeudaGlobalAlmacen.setText(String.format("TOTAL EN LA CALLE (FIADO): $ %.2f", totalCalle));

        if (indiceASeleccionar >= 0) {
            tablaClientes.setRowSelectionInterval(indiceASeleccionar, indiceASeleccionar);
        } else if (!listaClientesActual.isEmpty()) {
            tablaClientes.setRowSelectionInterval(0, 0);
        }
        cargarDetalleClienteSeleccionado();
    }

    private ClienteDeudor obtenerClienteSeleccionadoEnTabla() {
        int fila = tablaClientes.getSelectedRow();
        if (fila >= 0 && listaClientesActual != null && fila < listaClientesActual.size()) {
            return listaClientesActual.get(fila);
        }
        return null;
    }

    private void cargarDetalleClienteSeleccionado() {
        ClienteDeudor cli = obtenerClienteSeleccionadoEnTabla();
        modeloTicketsPendientes.setRowCount(0);
        modeloHistorialPagos.setRowCount(0);

        if (cli == null) {
            lblClienteSeleccionado.setText("Cliente seleccionado: (Ninguno)");
            lblDeudaClienteSeleccionado.setText("DEUDA PENDIENTE: $ 0.00");
            return;
        }

        lblClienteSeleccionado.setText("Cliente: " + cli.getNombreCompleto()
                + (cli.getDocumentoDni().isEmpty() ? "" : " (DNI " + cli.getDocumentoDni() + ")"));
        lblDeudaClienteSeleccionado.setText(String.format("DEUDA TOTAL: $ %.2f", cli.getDeudaTotalActual()));

        ticketsPendientesClienteActual = controlador.obtenerTicketsPendientesDeCliente(cli.getIdCliente());
        for (int i = 0; i < ticketsPendientesClienteActual.size(); i++) {
            Venta v = ticketsPendientesClienteActual.get(i);
            modeloTicketsPendientes.addRow(new Object[] {
                "Ticket #" + v.getIdVenta(),
                v.getFechaHora().toString(),
                String.format("$ %.2f", v.getMontoTotal()),
                String.format("$ %.2f", v.getSaldoPendiente()),
                v.getEstadoPago()
            });
        }

        List<PagoDeuda> pagos = controlador.obtenerHistorialPagosDeCliente(cli.getIdCliente());
        for (int i = 0; i < pagos.size(); i++) {
            PagoDeuda p = pagos.get(i);
            modeloHistorialPagos.addRow(new Object[] {
                "#" + p.getIdPago(),
                p.getFechaHora().toString(),
                String.format("$ %.2f", p.getMontoEntregado()),
                String.format("$ %.2f", p.getSaldoAnterior()),
                String.format("$ %.2f", p.getSaldoRestante()),
                p.getObservacion()
            });
        }
    }

    private void mostrarDialogoAltaCliente() {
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
                "Alta de Cliente para Cuenta Corriente (Fiado)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (op == JOptionPane.OK_OPTION) {
            String rta = controlador.registrarNuevoClienteDeudor(
                    txtNombre.getText(), txtDni.getText(), txtTel.getText(), txtDir.getText());
            if (rta.startsWith("OK:")) {
                alMostrarPanel();
                JOptionPane.showMessageDialog(this, rta, "Cliente Guardado", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this, rta, "Validación", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    private void verProductosDeTicketPendiente() {
        int fila = tablaTicketsPendientes.getSelectedRow();
        if (fila < 0 || ticketsPendientesClienteActual == null || fila >= ticketsPendientesClienteActual.size()) {
            JOptionPane.showMessageDialog(this, "Seleccione primero un ticket pendiente en la tabla superior derecha.");
            return;
        }
        Venta v = ticketsPendientesClienteActual.get(fila);
        StringBuilder sb = new StringBuilder();
        sb.append("DETALLE DE PRODUCTOS — TICKET N° ").append(v.getIdVenta()).append("\n");
        sb.append("Fecha: ").append(v.getFechaHora()).append("\n");
        sb.append(String.format("Total Original: $ %.2f  |  Saldo Pendiente Actual: $ %.2f\n",
                v.getMontoTotal(), v.getSaldoPendiente()));
        sb.append("-------------------------------------------------------------\n");
        List<DetalleVenta> dets = v.getDetalles();
        for (int i = 0; i < dets.size(); i++) {
            DetalleVenta d = dets.get(i);
            sb.append(" * [").append(d.getCodigoBarras()).append("] ")
              .append(d.getNombreProducto()).append(" -> $")
              .append(String.format("%.2f", d.getSubtotal())).append("\n");
        }
        JTextArea area = new JTextArea(sb.toString(), 14, 55);
        area.setEditable(false);
        area.setFont(new Font("Monospaced", Font.PLAIN, 13));
        JOptionPane.showMessageDialog(this, new JScrollPane(area),
                "Productos del Ticket Pendiente #" + v.getIdVenta(),
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void procesarPagoParcialCliente() {
        ClienteDeudor cli = obtenerClienteSeleccionadoEnTabla();
        if (cli == null) {
            JOptionPane.showMessageDialog(this, "Seleccione primero un cliente en la tabla izquierda.");
            return;
        }
        if (cli.getDeudaTotalActual() <= 0) {
            JOptionPane.showMessageDialog(this,
                    "El cliente '" + cli.getNombreCompleto() + "' no registra deuda pendiente actualmente.");
            return;
        }

        try {
            double monto = Double.parseDouble(txtMontoPago.getText().trim().replace(",", "."));
            if (monto <= 0) {
                JOptionPane.showMessageDialog(this, "El monto a entregar debe ser mayor a $0.00.");
                return;
            }
            if (monto > cli.getDeudaTotalActual() + 0.01) {
                JOptionPane.showMessageDialog(this,
                        String.format("El monto ingresado ($ %.2f) supera la deuda total actual del cliente ($ %.2f).",
                                monto, cli.getDeudaTotalActual()),
                        "Monto Excede Deuda", JOptionPane.WARNING_MESSAGE);
                return;
            }

            String medio = (String) cmbMedioPagoDeuda.getSelectedItem();
            String nota = txtObservacionPago.getText().trim();

            PagoDeuda recibo = controlador.registrarPagoDeudaCliente(cli.getIdCliente(), monto, medio, nota);
            if (recibo != null) {
                String resumenRecibo = String.format(
                        "RECIBO DE PAGO DE CUENTA CORRIENTE N° %d\n"
                        + "----------------------------------------------------\n"
                        + "Cliente          : %s\n"
                        + "Deuda Anterior   : $ %.2f\n"
                        + "Monto Entregado  : $ %.2f (%s)\n"
                        + "SALDO RESTANTE   : $ %.2f\n"
                        + "----------------------------------------------------\n"
                        + "Detalle de Imputación:\n%s",
                        recibo.getIdPago(),
                        cli.getNombreCompleto(),
                        recibo.getSaldoAnterior(),
                        recibo.getMontoEntregado(),
                        recibo.getMetodoPago(),
                        recibo.getSaldoRestante(),
                        recibo.getObservacion()
                );
                txtMontoPago.setText("0.00");
                alMostrarPanel();
                JOptionPane.showMessageDialog(this, resumenRecibo,
                        "Pago Registrado con Éxito", JOptionPane.INFORMATION_MESSAGE);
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
