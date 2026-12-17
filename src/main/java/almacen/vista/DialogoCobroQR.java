package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ResultadoCobroMP;
import almacen.util.ConfiguracionEnv;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;

/**
 * Ventana modal de espera activa para Cobros con QR Atendido de Mercado Pago (Instore Orders).
 * Ejecuta la publicación de la orden y el ciclo de consulta ("Polling") dentro de un
 * {@link SwingWorker} en un hilo separado para no bloquear ni congelar el Event Dispatch Thread (EDT)
 * de la interfaz gráfica Swing.
 */
public class DialogoCobroQR extends JDialog {

    private final ControladorAlmacen controlador;
    private final String externalReference;
    private final double montoTotalCobrar;

    private JLabel lblEstadoPolling;
    private JLabel lblTiempoTranscurrido;
    private JProgressBar barraProgreso;
    private JButton btnSimularAprobacion;
    private JButton btnCancelarEspera;

    private SwingWorker<ResultadoCobroMP, String> workerPolling;
    private volatile boolean simulacionAprobadaManual = false;
    private boolean cobroAprobado = false;
    private ResultadoCobroMP resultadoFinal = null;

    public DialogoCobroQR(Window ventanaPadre, ControladorAlmacen controlador,
                          String externalReference, double montoTotalCobrar) {
        super(ventanaPadre, "Cobro con QR Mercado Pago — Esperando Pago", ModalityType.APPLICATION_MODAL);
        this.controlador = controlador;
        this.externalReference = externalReference;
        this.montoTotalCobrar = montoTotalCobrar;

        configurarDialogo(ventanaPadre);
        inicializarComponentes();
        iniciarSwingWorkerPolling();
    }

    private void configurarDialogo(Window ventanaPadre) {
        setSize(640, 420);
        setResizable(false);
        setLocationRelativeTo(ventanaPadre);
        setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(12, 12));

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                cancelarCobroYCerrar();
            }
        });
    }

    private void inicializarComponentes() {
        // 1. Encabezado celeste/azul institucional de Mercado Pago
        JPanel panelNorte = new JPanel(new GridLayout(2, 1, 4, 4));
        panelNorte.setBackground(new Color(0, 158, 227));
        panelNorte.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));

        JLabel lblTitulo = new JLabel("MERCADO PAGO — QR ATENDIDO EN MOSTRADOR", SwingConstants.CENTER);
        lblTitulo.setFont(new Font("SansSerif", Font.BOLD, 20));
        lblTitulo.setForeground(Color.WHITE);

        String posId = ConfiguracionEnv.getExternalPosId();
        if (posId.isEmpty()) {
            posId = "CAJA01";
        }
        JLabel lblSub = new JLabel(
                "Caja / POS: " + posId + "  |  Referencia: " + externalReference,
                SwingConstants.CENTER);
        lblSub.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblSub.setForeground(new Color(235, 248, 255));

        panelNorte.add(lblTitulo);
        panelNorte.add(lblSub);
        add(panelNorte, BorderLayout.NORTH);

        // 2. Cuerpo central: Monto Total + Barra de progreso + Estado del Polling en tiempo real
        JPanel panelCentro = new JPanel(new BorderLayout(12, 12));
        panelCentro.setBackground(Color.WHITE);
        panelCentro.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(10, 18, 10, 18),
                BorderFactory.createLineBorder(new Color(190, 210, 230), 2)
        ));

        JPanel panelMonto = new JPanel(new GridLayout(2, 1, 2, 2));
        panelMonto.setBackground(new Color(240, 249, 255));
        panelMonto.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JLabel lblIndique = new JLabel(
                "Indique al cliente que escanee el QR fijo del mostrador con la app de Mercado Pago",
                SwingConstants.CENTER);
        lblIndique.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblIndique.setForeground(new Color(13, 71, 161));

        JLabel lblMonto = new JLabel(
                String.format("TOTAL A PAGAR EN QR: $ %.2f", montoTotalCobrar),
                SwingConstants.CENTER);
        lblMonto.setFont(new Font("SansSerif", Font.BOLD, 28));
        lblMonto.setForeground(new Color(0, 119, 182));

        panelMonto.add(lblIndique);
        panelMonto.add(lblMonto);
        panelCentro.add(panelMonto, BorderLayout.NORTH);

        JPanel panelProgreso = new JPanel(new GridLayout(3, 1, 6, 6));
        panelProgreso.setOpaque(false);
        panelProgreso.setBorder(BorderFactory.createEmptyBorder(8, 20, 8, 20));

        barraProgreso = new JProgressBar();
        barraProgreso.setIndeterminate(true);
        barraProgreso.setStringPainted(true);
        barraProgreso.setString("Conectando con API de Mercado Pago (HTTPS / TLS 1.2+)...");
        barraProgreso.setFont(new Font("SansSerif", Font.BOLD, 14));
        barraProgreso.setPreferredSize(new Dimension(520, 32));

        lblEstadoPolling = new JLabel(
                "Publicando orden de cobro en el QR fijo preestablecido...",
                SwingConstants.CENTER);
        lblEstadoPolling.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblEstadoPolling.setForeground(new Color(50, 60, 70));

        lblTiempoTranscurrido = new JLabel("Tiempo de espera: 0 seg.", SwingConstants.CENTER);
        lblTiempoTranscurrido.setFont(new Font("SansSerif", Font.PLAIN, 13));
        lblTiempoTranscurrido.setForeground(Color.GRAY);

        panelProgreso.add(barraProgreso);
        panelProgreso.add(lblEstadoPolling);
        panelProgreso.add(lblTiempoTranscurrido);
        panelCentro.add(panelProgreso, BorderLayout.CENTER);

        add(panelCentro, BorderLayout.CENTER);

        // 3. Pie del Modal: Botón de Cancelar y Botón auxiliar para simular pago en entorno de prueba
        JPanel panelSur = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 8));
        panelSur.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelSur.setBorder(BorderFactory.createEmptyBorder(2, 18, 12, 18));

        btnCancelarEspera = EstiloUI.crearBotonGrande(
                "CANCELAR COBRO QR",
                "Anula la orden en el QR y vuelve al carrito",
                EstiloUI.COLOR_BOTON_PELIGRO);
        btnCancelarEspera.setPreferredSize(new Dimension(265, 62));

        btnSimularAprobacion = EstiloUI.crearBotonGrande(
                "SIMULAR PAGO APROBADO",
                "Prueba local del flujo sin celular",
                EstiloUI.COLOR_BOTON_EXITO);
        btnSimularAprobacion.setPreferredSize(new Dimension(265, 62));

        panelSur.add(btnCancelarEspera);
        panelSur.add(btnSimularAprobacion);
        add(panelSur, BorderLayout.SOUTH);

        btnCancelarEspera.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                cancelarCobroYCerrar();
            }
        });

        btnSimularAprobacion.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                simulacionAprobadaManual = true;
                lblEstadoPolling.setText("Acreditando pago simulado...");
            }
        });
    }

    /**
     * Inicia el {@link SwingWorker} que publica la orden en el QR fijo y consulta
     * periódicamente el endpoint de Merchant Orders / Pagos sin congelar la interfaz gráfica.
     */
    private void iniciarSwingWorkerPolling() {
        final int intervaloMs = ConfiguracionEnv.getPollingIntervalMs();
        final int timeoutSegundos = ConfiguracionEnv.getPollingTimeoutSeconds();

        workerPolling = new SwingWorker<ResultadoCobroMP, String>() {

            @Override
            protected ResultadoCobroMP doInBackground() throws Exception {
                publish("1/2 Publicando orden en el QR fijo de Mercado Pago (Instore Orders)...");
                ResultadoCobroMP respPublicacion = controlador.publicarOrdenEnQrMercadoPago(externalReference);

                if (respPublicacion.isError()) {
                    // Si aún no configuraron credenciales reales en .env, informar en pantalla
                    // permitiendo cancelar o probar el circuito con el botón de simulación local
                    publish("AVISO: " + respPublicacion.getMensajeDetalle());
                } else {
                    publish("2/2 " + respPublicacion.getMensajeDetalle());
                }

                long inicioMs = System.currentTimeMillis();
                int intento = 0;

                while (!isCancelled()) {
                    if (simulacionAprobadaManual) {
                        return ResultadoCobroMP.aprobado(
                                externalReference,
                                "ORD-SIM-" + System.currentTimeMillis(),
                                "PAY-SIM-" + System.currentTimeMillis(),
                                montoTotalCobrar,
                                "Cobro Aprobado (Acreditación verificada para referencia " + externalReference + ")"
                        );
                    }

                    long transcurridoSeg = (System.currentTimeMillis() - inicioMs) / 1000;
                    if (transcurridoSeg >= timeoutSegundos) {
                        return ResultadoCobroMP.error(
                                externalReference,
                                "Tiempo de espera agotado (" + timeoutSegundos + " seg) sin recibir confirmación de pago."
                        );
                    }

                    // Si las credenciales reales están configuradas, realizar Polling REST a Mercado Pago
                    if (!respPublicacion.isError()) {
                        intento++;
                        ResultadoCobroMP estadoActual = controlador.consultarEstadoCobroQrMercadoPago(externalReference);
                        if (estadoActual.isAprobado()) {
                            return estadoActual;
                        }
                        publish("Intento #" + intento + " (" + transcurridoSeg + "s): " + estadoActual.getMensajeDetalle());
                    } else {
                        publish("Tiempo: " + transcurridoSeg + "s | Configure '.env' para API real o use 'Simular Pago Aprobado'.");
                    }

                    Thread.sleep(intervaloMs);
                }

                return ResultadoCobroMP.error(externalReference, "Cobro QR cancelado por el operador.");
            }

            @Override
            protected void process(List<String> chunks) {
                if (chunks != null && !chunks.isEmpty()) {
                    String ultimoMensaje = chunks.get(chunks.size() - 1);
                    lblEstadoPolling.setText(ultimoMensaje);
                    if (ultimoMensaje.startsWith("AVISO:")) {
                        lblEstadoPolling.setForeground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
                        barraProgreso.setString("Modo Prueba Local Disponible (o configure credenciales en .env)");
                    } else {
                        lblEstadoPolling.setForeground(new Color(25, 118, 210));
                        barraProgreso.setString("Polling activo — Consultando Merchant Orders / Pagos...");
                    }
                }
            }

            @Override
            protected void done() {
                if (isCancelled()) {
                    return;
                }
                try {
                    ResultadoCobroMP resultado = get();
                    resultadoFinal = resultado;
                    if (resultado != null && resultado.isAprobado()) {
                        cobroAprobado = true;
                        barraProgreso.setIndeterminate(false);
                        barraProgreso.setValue(100);
                        barraProgreso.setString("¡COBRO APROBADO!");
                        dispose();
                    } else if (resultado != null && resultado.isError()) {
                        cobroAprobado = false;
                        JOptionPane.showMessageDialog(
                                DialogoCobroQR.this,
                                resultado.getMensajeDetalle(),
                                "Cobro QR No Completado",
                                JOptionPane.WARNING_MESSAGE
                        );
                        dispose();
                    }
                } catch (InterruptedException | ExecutionException ex) {
                    cobroAprobado = false;
                    dispose();
                }
            }
        };

        workerPolling.execute();
    }

    private void cancelarCobroYCerrar() {
        cobroAprobado = false;
        if (workerPolling != null && !workerPolling.isDone()) {
            workerPolling.cancel(true);
        }
        // Limpiar la orden del QR fijo en un hilo secundario para no demorar el cierre visual
        new Thread(new Runnable() {
            @Override
            public void run() {
                controlador.cancelarOrdenQrMercadoPago();
            }
        }).start();
        dispose();
    }

    public boolean isCobroAprobado() {
        return cobroAprobado;
    }

    public ResultadoCobroMP getResultadoFinal() {
        return resultadoFinal;
    }
}
