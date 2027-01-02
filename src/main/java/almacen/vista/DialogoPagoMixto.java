package almacen.vista;

import almacen.modelo.ClienteDeudor;
import almacen.modelo.PagoVenta;
import almacen.util.MonedaUtil;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Diálogo modal para dividir el cobro de una venta en múltiples medios de pago
 * (por ejemplo: parte Efectivo + parte Mercado Pago QR / Transferencia / Tarjeta / Fiado).
 */
public class DialogoPagoMixto extends JDialog {

    private final BigDecimal totalVenta;
    private final List<ClienteDeudor> clientesDisponibles;
    private final List<PagoVenta> tramos = new ArrayList<>();

    private JComboBox<String> cmbMedio;
    private JTextField txtMontoTramo;
    private JComboBox<ClienteDeudor> cmbClienteFiado;
    private JPanel panelCliente;
    private JTextField txtRecibidoEfectivo;
    private JPanel panelEfectivoVuelto;
    private DefaultTableModel modeloTabla;
    private JTable tablaTramos;
    private JLabel lblResumenSaldo;

    private boolean confirmado = false;
    private Integer idClienteFiadoSeleccionado = null;
    private BigDecimal montoRecibidoEfectivo = MonedaUtil.CERO_MONEDA;

    public DialogoPagoMixto(Window padre, BigDecimal totalVenta, List<ClienteDeudor> clientesDisponibles) {
        super(padre, "Pago Mixto — Combinar Medios de Pago", ModalityType.APPLICATION_MODAL);
        this.totalVenta = MonedaUtil.maximoCeroMoneda(totalVenta);
        this.clientesDisponibles = clientesDisponibles != null ? clientesDisponibles : new ArrayList<>();
        inicializarUI();
        actualizarResumen();
        EstiloUI.ajustarDialogoAPantalla(this, padre, 640, 480, 560, 420);
    }

    private void inicializarUI() {
        setLayout(new BorderLayout(8, 8));
        getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JPanel panelNorte = new JPanel(new GridLayout(2, 1, 2, 2));
        panelNorte.setBackground(EstiloUI.COLOR_ENCABEZADO);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));

        JLabel lblTit = new JLabel("COBRO EN MÚLTIPLES MEDIOS (PAGO MIXTO)", SwingConstants.CENTER);
        lblTit.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblTit.setForeground(Color.WHITE);

        lblResumenSaldo = new JLabel("", SwingConstants.CENTER);
        lblResumenSaldo.setFont(new Font("SansSerif", Font.BOLD, 17));
        lblResumenSaldo.setForeground(new Color(255, 241, 118));

        panelNorte.add(lblTit);
        panelNorte.add(lblResumenSaldo);
        add(panelNorte, BorderLayout.NORTH);

        JPanel panelCentro = new JPanel(new BorderLayout(8, 8));
        panelCentro.setBackground(Color.WHITE);
        panelCentro.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));

        JPanel panelAgregar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        panelAgregar.setOpaque(false);

        cmbMedio = new JComboBox<>(new String[] {
            "EFECTIVO",
            "MERCADO PAGO QR",
            "TRANSFERENCIA",
            "TARJETA DE DÉBITO/CREDITO",
            "FIADO"
        });
        cmbMedio.setFont(EstiloUI.FUENTE_ETIQUETA);

        txtMontoTramo = new JTextField(10);
        txtMontoTramo.setFont(new Font("SansSerif", Font.BOLD, 15));

        JButton btnCompletarResto = new JButton("Resto");
        btnCompletarResto.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnCompletarResto.addActionListener(e -> {
            BigDecimal resto = calcularRestante();
            if (resto.compareTo(BigDecimal.ZERO) > 0) {
                txtMontoTramo.setText(resto.toPlainString());
            }
        });

        JButton btnAgregarTramo = new JButton("+ Agregar Tramo");
        btnAgregarTramo.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnAgregarTramo.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnAgregarTramo.setForeground(Color.WHITE);
        btnAgregarTramo.addActionListener(e -> agregarTramo());

        panelAgregar.add(new JLabel("Medio:"));
        panelAgregar.add(cmbMedio);
        panelAgregar.add(new JLabel("Monto $:"));
        panelAgregar.add(txtMontoTramo);
        panelAgregar.add(btnCompletarResto);
        panelAgregar.add(btnAgregarTramo);
        panelCentro.add(panelAgregar, BorderLayout.NORTH);

        modeloTabla = new DefaultTableModel(new String[] { "#", "Medio de Pago", "Monto ($)" }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaTramos = EstiloUI.crearTabla(modeloTabla);
        EstiloUI.configurarTabla(tablaTramos);
        panelCentro.add(new JScrollPane(tablaTramos), BorderLayout.CENTER);

        // Opciones condicionales (Cliente para tramo FIADO y recibido para tramo EFECTIVO)
        JPanel panelExtras = new JPanel(new GridLayout(0, 1, 4, 4));
        panelExtras.setOpaque(false);

        panelCliente = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        panelCliente.setOpaque(false);
        panelCliente.add(new JLabel("Cliente para saldo FIADO:"));
        cmbClienteFiado = new JComboBox<>();
        cmbClienteFiado.setPreferredSize(new Dimension(260, 30));
        for (ClienteDeudor c : clientesDisponibles) {
            cmbClienteFiado.addItem(c);
        }
        panelCliente.add(cmbClienteFiado);
        panelCliente.setVisible(false);

        panelEfectivoVuelto = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        panelEfectivoVuelto.setOpaque(false);
        panelEfectivoVuelto.add(new JLabel("Efectivo entregado (opcional, para calcular vuelto): $"));
        txtRecibidoEfectivo = new JTextField(10);
        txtRecibidoEfectivo.setFont(EstiloUI.FUENTE_CAMPO);
        panelEfectivoVuelto.add(txtRecibidoEfectivo);
        panelEfectivoVuelto.setVisible(false);

        panelExtras.add(panelCliente);
        panelExtras.add(panelEfectivoVuelto);
        panelCentro.add(panelExtras, BorderLayout.SOUTH);

        add(panelCentro, BorderLayout.CENTER);

        JPanel panelSur = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        panelSur.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JButton btnQuitar = new JButton("Quitar Tramo");
        btnQuitar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnQuitar.setBackground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
        btnQuitar.setForeground(Color.WHITE);
        btnQuitar.addActionListener(e -> quitarTramoSeleccionado());

        JButton btnCancelar = new JButton("Cancelar");
        btnCancelar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnCancelar.addActionListener(e -> {
            confirmado = false;
            dispose();
        });

        JButton btnConfirmar = new JButton("CONFIRMAR PAGO MIXTO");
        btnConfirmar.setFont(new Font("SansSerif", Font.BOLD, 14));
        btnConfirmar.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnConfirmar.setForeground(Color.WHITE);
        btnConfirmar.addActionListener(e -> confirmar());

        panelSur.add(btnQuitar);
        panelSur.add(btnCancelar);
        panelSur.add(btnConfirmar);
        add(panelSur, BorderLayout.SOUTH);
    }

    private BigDecimal calcularAcumulado() {
        BigDecimal suma = MonedaUtil.CERO_MONEDA;
        for (PagoVenta p : tramos) {
            suma = suma.add(p.getMontoDecimal());
        }
        return MonedaUtil.redondearMoneda(suma);
    }

    private BigDecimal calcularRestante() {
        return MonedaUtil.maximoCeroMoneda(totalVenta.subtract(calcularAcumulado()));
    }

    private void agregarTramo() {
        try {
            BigDecimal monto = MonedaUtil.redondearMoneda(
                    Double.parseDouble(txtMontoTramo.getText().trim().replace(",", ".")));
            if (monto.compareTo(BigDecimal.ZERO) <= 0) {
                JOptionPane.showMessageDialog(this, "Ingrese un monto mayor a $0.00.");
                return;
            }
            BigDecimal restante = calcularRestante();
            if (monto.compareTo(restante.add(new BigDecimal("0.01"))) > 0) {
                JOptionPane.showMessageDialog(this,
                        String.format("El monto supera el saldo restante ($ %.2f).", Double.valueOf(restante.doubleValue())));
                return;
            }
            String medio = (String) cmbMedio.getSelectedItem();
            tramos.add(new PagoVenta(medio, monto));
            actualizarResumen();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Ingrese un valor numérico válido.");
        }
    }

    private void quitarTramoSeleccionado() {
        int row = tablaTramos.getSelectedRow();
        if (row >= 0 && row < tramos.size()) {
            tramos.remove(row);
            actualizarResumen();
        }
    }

    private void actualizarResumen() {
        modeloTabla.setRowCount(0);
        boolean tieneFiado = false;
        BigDecimal totalEfectivo = MonedaUtil.CERO_MONEDA;
        for (int i = 0; i < tramos.size(); i++) {
            PagoVenta p = tramos.get(i);
            modeloTabla.addRow(new Object[] {
                Integer.valueOf(i + 1),
                p.getMetodoPago(),
                String.format("$ %.2f", Double.valueOf(p.getMonto()))
            });
            if ("FIADO".equalsIgnoreCase(p.getMetodoPago())) {
                tieneFiado = true;
            }
            if ("EFECTIVO".equalsIgnoreCase(p.getMetodoPago())) {
                totalEfectivo = totalEfectivo.add(p.getMontoDecimal());
            }
        }

        BigDecimal acumulado = calcularAcumulado();
        BigDecimal restante = calcularRestante();
        lblResumenSaldo.setText(String.format(
                "Total: $ %.2f  |  Cargado: $ %.2f  |  Restante: $ %.2f",
                Double.valueOf(totalVenta.doubleValue()),
                Double.valueOf(acumulado.doubleValue()),
                Double.valueOf(restante.doubleValue())));
        txtMontoTramo.setText(restante.compareTo(BigDecimal.ZERO) > 0 ? restante.toPlainString() : "");

        panelCliente.setVisible(tieneFiado);
        panelEfectivoVuelto.setVisible(totalEfectivo.compareTo(BigDecimal.ZERO) > 0);
        if (totalEfectivo.compareTo(BigDecimal.ZERO) > 0 && txtRecibidoEfectivo.getText().trim().isEmpty()) {
            txtRecibidoEfectivo.setText(totalEfectivo.toPlainString());
        }
        revalidate();
        repaint();
    }

    private void confirmar() {
        if (tramos.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Agregue al menos un tramo de pago.");
            return;
        }
        BigDecimal restante = totalVenta.subtract(calcularAcumulado()).abs();
        if (restante.compareTo(new BigDecimal("0.01")) > 0) {
            JOptionPane.showMessageDialog(this,
                    String.format("Falta cubrir $ %.2f para completar el total de la venta.",
                            Double.valueOf(calcularRestante().doubleValue())));
            return;
        }

        boolean tieneFiado = false;
        BigDecimal totalEfectivo = MonedaUtil.CERO_MONEDA;
        for (PagoVenta p : tramos) {
            if ("FIADO".equalsIgnoreCase(p.getMetodoPago())) {
                tieneFiado = true;
            }
            if ("EFECTIVO".equalsIgnoreCase(p.getMetodoPago())) {
                totalEfectivo = totalEfectivo.add(p.getMontoDecimal());
            }
        }

        if (tieneFiado) {
            ClienteDeudor cli = (ClienteDeudor) cmbClienteFiado.getSelectedItem();
            if (cli == null) {
                JOptionPane.showMessageDialog(this, "Debe seleccionar un cliente registrado para el tramo FIADO.");
                return;
            }
            idClienteFiadoSeleccionado = Integer.valueOf(cli.getIdCliente());
        }

        if (totalEfectivo.compareTo(BigDecimal.ZERO) > 0 && !txtRecibidoEfectivo.getText().trim().isEmpty()) {
            try {
                BigDecimal rec = MonedaUtil.redondearMoneda(
                        Double.parseDouble(txtRecibidoEfectivo.getText().trim().replace(",", ".")));
                if (rec.compareTo(totalEfectivo) < 0) {
                    JOptionPane.showMessageDialog(this, "El efectivo entregado no puede ser menor al tramo en efectivo.");
                    return;
                }
                montoRecibidoEfectivo = rec;
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Monto de efectivo entregado inválido.");
                return;
            }
        }

        confirmado = true;
        dispose();
    }

    public boolean isConfirmado() {
        return confirmado;
    }

    public List<PagoVenta> getTramos() {
        return tramos;
    }

    public Integer getIdClienteFiadoSeleccionado() {
        return idClienteFiadoSeleccionado;
    }

    public BigDecimal getMontoRecibidoEfectivo() {
        return montoRecibidoEfectivo;
    }

    public BigDecimal getTotalMercadoPagoQr() {
        BigDecimal suma = MonedaUtil.CERO_MONEDA;
        for (PagoVenta p : tramos) {
            if (p.getMetodoPago().toUpperCase().contains("MERCADO PAGO")) {
                suma = suma.add(p.getMontoDecimal());
            }
        }
        return MonedaUtil.redondearMoneda(suma);
    }
}
