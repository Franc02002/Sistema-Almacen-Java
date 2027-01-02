package almacen.vista;

import almacen.util.MonedaUtil;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Diálogo ágil para cobro en efectivo con cálculo de vuelto en vivo
 * y botones de billetes rápidos.
 */
public class DialogoCobroEfectivo extends JDialog {

    private final BigDecimal totalACobrar;
    private final BigDecimal efectivoDisponibleEnCaja;
    private JTextField txtPagaCon;
    private JLabel lblVuelto;
    private JLabel lblAvisoCaja;
    private boolean confirmado = false;
    private BigDecimal montoRecibido = MonedaUtil.CERO_MONEDA;

    public DialogoCobroEfectivo(Window padre, BigDecimal totalACobrar) {
        this(padre, totalACobrar, null);
    }

    public DialogoCobroEfectivo(Window padre, BigDecimal totalACobrar, BigDecimal efectivoDisponibleEnCaja) {
        super(padre, "Cobro en Efectivo — Cálculo de Vuelto", ModalityType.APPLICATION_MODAL);
        this.totalACobrar = MonedaUtil.maximoCeroMoneda(totalACobrar);
        this.efectivoDisponibleEnCaja = efectivoDisponibleEnCaja;
        inicializarUI();
        actualizarVueltoEnVivo();
        EstiloUI.ajustarDialogoAPantalla(this, padre, 520, 415, 460, 365);
    }

    private void inicializarUI() {
        setLayout(new BorderLayout(10, 10));
        getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JPanel panelNorte = new JPanel(new GridLayout(2, 1, 2, 2));
        panelNorte.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));

        JLabel lblTit = new JLabel("TOTAL A COBRAR EN EFECTIVO", SwingConstants.CENTER);
        lblTit.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTit.setForeground(new Color(230, 250, 235));

        JLabel lblTotal = new JLabel(String.format("$ %.2f", Double.valueOf(totalACobrar.doubleValue())),
                SwingConstants.CENTER);
        lblTotal.setFont(new Font("SansSerif", Font.BOLD, 30));
        lblTotal.setForeground(Color.WHITE);

        panelNorte.add(lblTit);
        panelNorte.add(lblTotal);
        add(panelNorte, BorderLayout.NORTH);

        JPanel panelCentro = new JPanel(new BorderLayout(8, 10));
        panelCentro.setBackground(Color.WHITE);
        panelCentro.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));

        JPanel panelEntrada = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 4));
        panelEntrada.setOpaque(false);
        JLabel lblPaga = new JLabel("Paga con ($):");
        lblPaga.setFont(new Font("SansSerif", Font.BOLD, 17));
        txtPagaCon = new JTextField(totalACobrar.toPlainString(), 12);
        txtPagaCon.setFont(new Font("SansSerif", Font.BOLD, 22));
        txtPagaCon.setHorizontalAlignment(SwingConstants.RIGHT);
        txtPagaCon.setPreferredSize(new Dimension(180, 42));
        txtPagaCon.selectAll();
        panelEntrada.add(lblPaga);
        panelEntrada.add(txtPagaCon);
        panelCentro.add(panelEntrada, BorderLayout.NORTH);

        JPanel panelBilletes = new JPanel(new GridLayout(2, 3, 6, 6));
        panelBilletes.setOpaque(false);
        panelBilletes.add(crearBotonRapido("Exacto", totalACobrar));
        panelBilletes.add(crearBotonRapido("$ 1.000", new BigDecimal("1000.00")));
        panelBilletes.add(crearBotonRapido("$ 2.000", new BigDecimal("2000.00")));
        panelBilletes.add(crearBotonRapido("$ 5.000", new BigDecimal("5000.00")));
        panelBilletes.add(crearBotonRapido("$ 10.000", new BigDecimal("10000.00")));
        panelBilletes.add(crearBotonRapido("$ 20.000", new BigDecimal("20000.00")));
        panelCentro.add(panelBilletes, BorderLayout.CENTER);

        JPanel panelResultado = new JPanel(new BorderLayout(0, 6));
        panelResultado.setOpaque(false);

        lblVuelto = new JLabel("VUELTO: $ 0.00", SwingConstants.CENTER);
        lblVuelto.setFont(new Font("SansSerif", Font.BOLD, 24));
        lblVuelto.setForeground(EstiloUI.colorTextoExito());
        lblVuelto.setBorder(BorderFactory.createEmptyBorder(8, 0, 2, 0));

        lblAvisoCaja = new JLabel("", SwingConstants.CENTER);
        lblAvisoCaja.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblAvisoCaja.setOpaque(true);
        lblAvisoCaja.setBackground(EstiloUI.colorSuperficieAdvertencia());
        lblAvisoCaja.setForeground(EstiloUI.colorTextoAdvertencia());
        lblAvisoCaja.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_ADVERTENCIA, 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        lblAvisoCaja.setVisible(false);

        panelResultado.add(lblVuelto, BorderLayout.NORTH);
        panelResultado.add(lblAvisoCaja, BorderLayout.CENTER);
        panelCentro.add(panelResultado, BorderLayout.SOUTH);

        add(panelCentro, BorderLayout.CENTER);

        JPanel panelSur = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        panelSur.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JButton btnCancelar = new JButton("Cancelar [ESC]");
        btnCancelar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnCancelar.addActionListener(e -> {
            confirmado = false;
            dispose();
        });

        JButton btnConfirmar = new JButton("CONFIRMAR COBRO [ENTER]");
        btnConfirmar.setFont(new Font("SansSerif", Font.BOLD, 14));
        btnConfirmar.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnConfirmar.setForeground(Color.WHITE);
        btnConfirmar.setPreferredSize(new Dimension(230, 38));
        btnConfirmar.addActionListener(e -> confirmar());

        panelSur.add(btnCancelar);
        panelSur.add(btnConfirmar);
        add(panelSur, BorderLayout.SOUTH);

        txtPagaCon.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                actualizarVueltoEnVivo();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                actualizarVueltoEnVivo();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                actualizarVueltoEnVivo();
            }
        });

        getRootPane().setDefaultButton(btnConfirmar);
        getRootPane().registerKeyboardAction(
                e -> {
                    confirmado = false;
                    dispose();
                },
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private JButton crearBotonRapido(String texto, BigDecimal monto) {
        JButton b = new JButton(texto);
        b.setFont(EstiloUI.FUENTE_ETIQUETA);
        b.addActionListener(e -> {
            txtPagaCon.setText(monto.toPlainString());
            actualizarVueltoEnVivo();
        });
        return b;
    }

    private void actualizarVueltoEnVivo() {
        try {
            String raw = txtPagaCon.getText().trim().replace(",", ".");
            if (raw.isEmpty()) {
                lblVuelto.setForeground(EstiloUI.colorTextoPeligro());
                lblVuelto.setText("INGRESE MONTO");
                lblAvisoCaja.setVisible(false);
                return;
            }
            BigDecimal recibido = MonedaUtil.redondearMoneda(Double.parseDouble(raw));
            BigDecimal dif = MonedaUtil.redondearMoneda(recibido.subtract(totalACobrar));
            if (dif.compareTo(BigDecimal.ZERO) < 0) {
                lblVuelto.setForeground(EstiloUI.colorTextoPeligro());
                lblVuelto.setText(String.format("FALTAN: $ %.2f", Double.valueOf(dif.abs().doubleValue())));
                lblAvisoCaja.setVisible(false);
            } else {
                lblVuelto.setForeground(EstiloUI.colorTextoExito());
                lblVuelto.setText(String.format("VUELTO: $ %.2f", Double.valueOf(dif.doubleValue())));
                if (efectivoDisponibleEnCaja != null && dif.compareTo(efectivoDisponibleEnCaja) > 0) {
                    lblAvisoCaja.setBackground(EstiloUI.colorSuperficieAdvertencia());
                    lblAvisoCaja.setForeground(EstiloUI.colorTextoAdvertencia());
                    lblAvisoCaja.setText(String.format(
                            "<html><center>Aviso: el efectivo estimado en caja ($ %.2f) es menor al vuelto ($ %.2f).<br>"
                                    + "Puede cobrar igual; si usa cambio externo, regístrelo como ingreso en Caja.</center></html>",
                            Double.valueOf(efectivoDisponibleEnCaja.doubleValue()),
                            Double.valueOf(dif.doubleValue())));
                    lblAvisoCaja.setVisible(true);
                } else {
                    lblAvisoCaja.setVisible(false);
                }
            }
        } catch (NumberFormatException ex) {
            lblVuelto.setForeground(EstiloUI.colorTextoPeligro());
            lblVuelto.setText("MONTO INVÁLIDO");
            lblAvisoCaja.setVisible(false);
        }
    }

    private void confirmar() {
        try {
            BigDecimal recibido = MonedaUtil.redondearMoneda(
                    Double.parseDouble(txtPagaCon.getText().trim().replace(",", ".")));
            if (recibido.compareTo(totalACobrar) < 0) {
                JOptionPane.showMessageDialog(this,
                        "El monto recibido es menor al total a cobrar ($ "
                                + String.format("%.2f", Double.valueOf(totalACobrar.doubleValue())) + ").",
                        "Monto Insuficiente", JOptionPane.WARNING_MESSAGE);
                return;
            }
            this.montoRecibido = recibido;
            this.confirmado = true;
            dispose();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Ingrese un monto numérico válido.");
        }
    }

    public boolean isConfirmado() {
        return confirmado;
    }

    public BigDecimal getMontoRecibido() {
        return montoRecibido;
    }
}
