package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.Producto;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Ventana emergente modal (JDialog) para el flujo de Productos por Peso (Kilos/Gramos).
 * Solicita ÚNICAMENTE el monto total en pesos ($) que el cliente pagará por el artículo
 * (por ejemplo, $2500 de carne) y delega en la capa Lógica ({@link ControladorAlmacen})
 * el cálculo matemático de la cantidad exacta de kilos y gramos vendidos:
 * <pre>
 *   Kilos Vendidos  = Monto Ingresado ($) / Precio por Kilo ($/Kg)
 *   Gramos Vendidos = round(Kilos Vendidos * 1000)
 * </pre>
 */
public class DialogoPesoKilo extends JDialog {

    private final Producto producto;
    private final ControladorAlmacen controlador;
    private JTextField txtMontoPesos;
    private JLabel lblPesoInferido;
    private JLabel lblFormulaDetalle;
    private boolean confirmado;
    private double montoConfirmado;
    private double kilosConfirmados;
    private int gramosConfirmados;

    public DialogoPesoKilo(Window ventanaPadre, Producto producto, ControladorAlmacen controlador) {
        super(ventanaPadre, "Venta por Peso (Monto en $) — " + producto.getNombre(), ModalityType.APPLICATION_MODAL);
        this.producto = producto;
        this.controlador = controlador;
        this.confirmado = false;
        this.montoConfirmado = 0.0;
        this.kilosConfirmados = 0.0;
        this.gramosConfirmados = 0;

        setSize(620, 440);
        setResizable(false);
        setLocationRelativeTo(ventanaPadre);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(12, 12));

        inicializarComponentes();
        recalcularVistaPrevia();
    }

    private void inicializarComponentes() {
        // 1. Encabezado con información del producto y su Precio por Kilo configurado en la BD
        JPanel panelNorte = new JPanel(new GridLayout(2, 1, 4, 4));
        panelNorte.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));

        JLabel lblTitulo = new JLabel(
                "PRODUCTO PESABLE: " + producto.getNombre().toUpperCase(),
                SwingConstants.CENTER);
        lblTitulo.setFont(new Font("SansSerif", Font.BOLD, 19));
        lblTitulo.setForeground(Color.WHITE);

        JLabel lblSub = new JLabel(
                String.format("Rubro: %s  |  Precio por Kilo: $ %.2f / Kg  |  Stock disponible: %.3f Kg",
                        producto.getCategoria(), producto.getPrecioUnitario(), producto.getStockActual()),
                SwingConstants.CENTER);
        lblSub.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblSub.setForeground(new Color(225, 240, 255));

        panelNorte.add(lblTitulo);
        panelNorte.add(lblSub);
        add(panelNorte, BorderLayout.NORTH);

        // 2. Panel Central: Solicita únicamente el monto total en pesos ($) que pagará el cliente
        JPanel panelCentro = new JPanel(new BorderLayout(10, 10));
        panelCentro.setBackground(Color.WHITE);
        panelCentro.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(8, 18, 8, 18),
                BorderFactory.createLineBorder(new Color(200, 205, 215), 2)
        ));

        JPanel panelIngreso = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 14));
        panelIngreso.setOpaque(false);
        JLabel lblIngrese = new JLabel("Monto a pagar por el cliente ($):");
        lblIngrese.setFont(new Font("SansSerif", Font.BOLD, 18));

        txtMontoPesos = new JTextField("2500", 9);
        txtMontoPesos.setFont(new Font("Monospaced", Font.BOLD, 24));
        txtMontoPesos.setHorizontalAlignment(SwingConstants.CENTER);
        txtMontoPesos.selectAll();

        panelIngreso.add(lblIngrese);
        panelIngreso.add(txtMontoPesos);
        panelCentro.add(panelIngreso, BorderLayout.NORTH);

        // Botones de montos frecuentes en mostrador
        JPanel panelAtajos = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
        panelAtajos.setOpaque(false);
        int[] montosRapidos = new int[] {500, 1000, 1500, 2000, 2500, 3500, 5000};

        for (int i = 0; i < montosRapidos.length; i++) {
            final int monto = montosRapidos[i];
            JButton btnMonto = new JButton("$ " + monto);
            btnMonto.setFont(new Font("SansSerif", Font.BOLD, 13));
            btnMonto.setBackground(new Color(235, 240, 248));
            btnMonto.setFocusPainted(false);
            btnMonto.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    txtMontoPesos.setText(String.valueOf(monto));
                    recalcularVistaPrevia();
                    txtMontoPesos.requestFocusInWindow();
                }
            });
            panelAtajos.add(btnMonto);
        }
        panelCentro.add(panelAtajos, BorderLayout.CENTER);

        // Panel inferior central con el peso exacto inferido por la capa Lógica
        JPanel panelCalculo = new JPanel(new GridLayout(2, 1, 4, 4));
        panelCalculo.setBackground(new Color(232, 245, 233));
        panelCalculo.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));

        lblFormulaDetalle = new JLabel("Fórmula (Monto / Precio x Kg): $ 0.00 / $ 0.00", SwingConstants.CENTER);
        lblFormulaDetalle.setFont(new Font("SansSerif", Font.PLAIN, 14));

        lblPesoInferido = new JLabel("PESO INFERIDO A DESCONTAR: 0.000 Kg (0 gr)", SwingConstants.CENTER);
        lblPesoInferido.setFont(new Font("SansSerif", Font.BOLD, 22));
        lblPesoInferido.setForeground(new Color(27, 94, 32));

        panelCalculo.add(lblFormulaDetalle);
        panelCalculo.add(lblPesoInferido);
        panelCentro.add(panelCalculo, BorderLayout.SOUTH);
        add(panelCentro, BorderLayout.CENTER);

        // 3. Botonera inferior
        JPanel panelSur = new JPanel(new GridLayout(1, 2, 14, 0));
        panelSur.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelSur.setBorder(BorderFactory.createEmptyBorder(4, 18, 14, 18));

        JButton btnCancelar = EstiloUI.crearBotonGrande(
                "CANCELAR [ESC]", "Volver sin agregar", EstiloUI.COLOR_BOTON_PELIGRO);
        btnCancelar.setPreferredSize(new Dimension(240, 62));

        JButton btnConfirmar = EstiloUI.crearBotonGrande(
                "CONFIRMAR MONTO [ENTER]", "Agregar al ticket y calcular peso", EstiloUI.COLOR_BOTON_EXITO);
        btnConfirmar.setPreferredSize(new Dimension(240, 62));

        panelSur.add(btnCancelar);
        panelSur.add(btnConfirmar);
        add(panelSur, BorderLayout.SOUTH);

        txtMontoPesos.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { recalcularVistaPrevia(); }
            @Override public void removeUpdate(DocumentEvent e) { recalcularVistaPrevia(); }
            @Override public void changedUpdate(DocumentEvent e) { recalcularVistaPrevia(); }
        });

        txtMontoPesos.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    confirmarMonto();
                } else if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    confirmado = false;
                    dispose();
                }
            }
        });

        btnConfirmar.addActionListener(new ActionListener() {
            @Override public void actionPerformed(ActionEvent e) { confirmarMonto(); }
        });
        btnCancelar.addActionListener(new ActionListener() {
            @Override public void actionPerformed(ActionEvent e) { confirmado = false; dispose(); }
        });
    }

    private void recalcularVistaPrevia() {
        try {
            String textoLimpio = txtMontoPesos.getText().trim().replace("$", "").replace(",", ".");
            double monto = Double.parseDouble(textoLimpio);
            if (monto > 0) {
                double kilos = controlador.calcularKilosDesdeMonto(monto, producto.getPrecioUnitario());
                int gramos = controlador.calcularGramosDesdeMonto(monto, producto.getPrecioUnitario());
                lblFormulaDetalle.setText(String.format(
                        "Cálculo en Capa Lógica: $ %.2f / $ %.2f por Kg",
                        monto, producto.getPrecioUnitario()));
                lblPesoInferido.setText(String.format(
                        "CANTIDAD INFERIDA: %.3f Kg (%d gr)",
                        kilos, gramos));
                return;
            }
        } catch (NumberFormatException exIgnorado) {
            // Usuario editando el campo
        }
        lblFormulaDetalle.setText("Ingrese únicamente el monto en pesos ($) que pagará el cliente");
        lblPesoInferido.setText("CANTIDAD INFERIDA: 0.000 Kg (0 gr)");
    }

    private void confirmarMonto() {
        try {
            String textoLimpio = txtMontoPesos.getText().trim().replace("$", "").replace(",", ".");
            double monto = Double.parseDouble(textoLimpio);
            if (monto <= 0) {
                JOptionPane.showMessageDialog(this,
                        "El monto a pagar debe ser mayor a $0.00.",
                        "Monto Inválido", JOptionPane.WARNING_MESSAGE);
                txtMontoPesos.requestFocusInWindow();
                return;
            }
            this.montoConfirmado = Math.round(monto * 100.0) / 100.0;
            this.kilosConfirmados = controlador.calcularKilosDesdeMonto(this.montoConfirmado, producto.getPrecioUnitario());
            this.gramosConfirmados = controlador.calcularGramosDesdeMonto(this.montoConfirmado, producto.getPrecioUnitario());
            this.confirmado = true;
            dispose();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "Ingrese un monto numérico válido en pesos (por ejemplo: 2500 o 1850.50).",
                    "Formato Inválido", JOptionPane.WARNING_MESSAGE);
            txtMontoPesos.selectAll();
            txtMontoPesos.requestFocusInWindow();
        }
    }

    public boolean isConfirmado() {
        return confirmado;
    }

    public double getMontoConfirmado() {
        return montoConfirmado;
    }

    public double getKilosConfirmados() {
        return kilosConfirmados;
    }

    public int getGramosConfirmados() {
        return gramosConfirmados;
    }
}
