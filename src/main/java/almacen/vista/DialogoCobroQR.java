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
 * Ventana modal de espera activa para Cobros con QR Atendido de Mercado Pago
 * (Instore Orders).
 *
 * TEORÍA BASE DE SWING Y CONCURRENCIA QUE APLICA ESTA CLASE:
 * 1) Hereda de JDialog (no de JPanel ni JFrame): un JDialog es una ventana
 * secundaria
 * dependiente de una ventana padre. Al configurarla como MODAL, bloquea la
 * interacción
 * con el resto de la aplicación hasta que este diálogo se cierre con dispose().
 * 2) Single-Thread Rule de Swing (EDT): todos los componentes gráficos (JLabel,
 * JButton,
 * JProgressBar) solo pueden crearse y modificarse desde un único hilo llamado
 * Event Dispatch Thread (EDT).
 * 3) Por qué existe SwingWorker: las llamadas HTTP a Mercado Pago y las esperas
 * (Thread.sleep) son operaciones bloqueantes. Si corrieran en el EDT,
 * congelarían
 * toda la interfaz gráfica. SwingWorker ejecuta la lógica de red en un hilo de
 * fondo
 * (doInBackground) y sincroniza las actualizaciones visuales de vuelta al EDT
 * (process y done).
 */
public class DialogoCobroQR extends JDialog {

    // =========================================================================
    // ATRIBUTOS DE ENTRADA (INMUTABLES: final)
    // Se reciben por constructor y no cambian durante el ciclo de vida del diálogo.
    // =========================================================================
    // Referencia al controlador (capa de negocio) para delegar llamadas a
    // MercadoPagoService.
    private final ControladorAlmacen controlador;
    // Identificador único de esta venta (ej. "POS-173..."), usado para vincular el
    // ticket local con la orden en MP.
    private final String externalReference;
    // Importe exacto a cobrar que se muestra en pantalla y se valida al aprobar.
    private final double montoTotalCobrar;
    // Indica si MP_MODO_SIMULACION=true en .env; en producción (false) oculta y bloquea toda simulación.
    private final boolean modoSimulacion;

    // =========================================================================
    // COMPONENTES VISUALES DE SWING (solo deben modificarse desde el EDT)
    // =========================================================================
    private JLabel lblEstadoPolling; // Texto dinámico que muestra cada intento de consulta a MP.
    private JLabel lblTiempoTranscurrido; // Etiqueta pensada para mostrar el tiempo transcurrido.
    private JProgressBar barraProgreso; // Barra animada que indica actividad de red en segundo plano.
    private JButton btnSimularAprobacion; // Botón de prueba local (OBJETIVO DEL PARCHE 1: no debe existir en
                                          // producción).
    private JButton btnCancelarEspera; // Botón para abortar la espera y cancelar la orden en el QR.

    // =========================================================================
    // ESTADO DE CONCURRENCIA Y RESULTADO DEL DIÁLOGO
    // =========================================================================
    // SwingWorker<T, V>:
    // - T = ResultadoCobroMP -> tipo de dato que devuelve doInBackground() al
    // terminar y se lee con get() en done().
    // - V = String -> tipo de dato intermedio que manda publish(...) y recibe
    // process(List<String>).
    private SwingWorker<ResultadoCobroMP, String> workerPolling;

    // TEORÍA CONCURRENCIA (volatile):
    // Esta bandera es ESCRITA por el EDT (al hacer clic en btnSimularAprobacion) y
    // LEÍDA
    // por el hilo secundario del SwingWorker (dentro del while de doInBackground).
    // Sin 'volatile', el hilo del worker podría cachear el valor 'false' en
    // registro/caché de CPU
    // y no ver nunca el cambio a 'true' (problema de visibilidad en el Java Memory
    // Model).
    private volatile boolean simulacionAprobadaManual = false;

    // Bandera de salida que leerá VentanaNuevaVenta después de que este diálogo se
    // cierre (dispose()).
    private boolean cobroAprobado = false;
    // Objeto con el detalle completo de la respuesta de MP (ID de orden, ID de
    // pago, mensaje).
    private ResultadoCobroMP resultadoFinal = null;

    /**
     * Constructor del diálogo modal.
     * Al ser invocado desde VentanaNuevaVenta (en el EDT), arma la ventana y
     * dispara el worker.
     */
    public DialogoCobroQR(Window ventanaPadre, ControladorAlmacen controlador,
            String externalReference, double montoTotalCobrar) {
        // Llama al constructor de JDialog:
        // - ventanaPadre: ventana dueña (VentanaMenuPrincipal) sobre la cual se
        // centrará este diálogo.
        // - título: texto en la barra superior de la ventana.
        // - ModalityType.APPLICATION_MODAL: bloquea TODAS las demás ventanas de la app
        // hasta que se llame a dispose().
        // Además, cuando VentanaNuevaVenta llame a dialogoQR.setVisible(true), su
        // ejecución queda pausada
        // justo en esa línea hasta que este diálogo se cierre.
        super(ventanaPadre, "Cobro con QR Mercado Pago — Esperando Pago", ModalityType.APPLICATION_MODAL);
        this.controlador = controlador;
        this.externalReference = externalReference;
        this.montoTotalCobrar = montoTotalCobrar;
        ConfiguracionEnv.recargar();
        this.modoSimulacion = ConfiguracionEnv.isModoSimulacionActivo();

        configurarDialogo(ventanaPadre);
        inicializarComponentes();
        EstiloUI.ajustarDialogoAPantalla(this, ventanaPadre, 640, 420, 540, 370);
        iniciarSwingWorkerPolling();
    }

    /**
     * Configura las propiedades estructurales de la ventana (tamaño, posición,
     * layout y cierre).
     */
    private void configurarDialogo(Window ventanaPadre) {
        setSize(640, 420); // Dimensiones base iniciales ajustadas luego por EstiloUI.ajustarDialogoAPantalla.
        setResizable(true); // Permite redimensionar libremente si el escalado DPI del sistema lo requiere.
        setLocationRelativeTo(ventanaPadre); // Centra el diálogo respecto a la ventana padre.
        // DO_NOTHING_ON_CLOSE desactiva el cierre automático de la cruz "X".
        // ¿Por qué? Porque cerrar directo dejaría el SwingWorker vivo y la orden
        // cargada en el QR físico.
        setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        // BorderLayout(12, 12): divide el diálogo en 5 zonas (NORTH, SOUTH, EAST, WEST,
        // CENTER)
        // dejando 12px de separación horizontal y vertical entre ellas.
        setLayout(new BorderLayout(12, 12));

        // WindowAdapter es una clase abstracta que implementa WindowListener con
        // métodos vacíos,
        // permitiéndonos sobrescribir SOLO windowClosing (el evento de la cruz "X").
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                // Redirige la cruz "X" al mismo flujo seguro que el botón "CANCELAR COBRO QR".
                cancelarCobroYCerrar();
            }
        });
    }

    /**
     * Construye toda la jerarquía de paneles, etiquetas y botones (corre en el
     * EDT).
     * En Swing los contenedores se anidan: cada JPanel tiene su propio
     * LayoutManager.
     */
    private void inicializarComponentes() {
        // ---------------------------------------------------------------------
        // 1. ZONA NORTE (Encabezado celeste/azul institucional de Mercado Pago)
        // ---------------------------------------------------------------------
        // GridLayout(2, 1, 4, 4): 2 filas, 1 columna, 4px de margen entre componentes.
        JPanel panelNorte = new JPanel(new GridLayout(2, 1, 4, 4));
        panelNorte.setBackground(new Color(0, 158, 227));
        // EmptyBorder funciona como "padding" interno (arriba, izquierda, abajo,
        // derecha).
        panelNorte.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));

        JLabel lblTitulo = new JLabel("MERCADO PAGO COBRO POR QR", SwingConstants.CENTER);
        lblTitulo.setFont(new Font("SansSerif", Font.BOLD, 20));
        lblTitulo.setForeground(Color.WHITE);

        // Lee el identificador de caja (EXTERNAL_POS_ID) desde (.env).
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
        // Inserta el encabezado en la zona NORTH del BorderLayout principal del
        // JDialog.
        add(panelNorte, BorderLayout.NORTH);

        // ---------------------------------------------------------------------
        // 2. ZONA CENTRAL: Monto Total + Barra de progreso + Estado del Polling
        // ---------------------------------------------------------------------
        JPanel panelCentro = new JPanel(new BorderLayout(12, 12));
        panelCentro.setBackground(Color.WHITE);
        // CompoundBorder combina dos bordes: uno externo (margen vacío) y uno interno
        // (línea celeste de 2px).
        panelCentro.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(10, 18, 10, 18),
                BorderFactory.createLineBorder(new Color(190, 210, 230), 2)));

        // Subpanel superior dentro del centro: instrucción al cliente + monto
        // destacado.
        JPanel panelMonto = new JPanel(new GridLayout(2, 1, 2, 2));
        panelMonto.setBackground(new Color(240, 249, 255));
        panelMonto.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JLabel lblIndique = new JLabel(
                "<html><center>Indique al cliente que escanee el QR fijo del mostrador con la app de Mercado Pago</center></html>",
                SwingConstants.CENTER);
        lblIndique.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblIndique.setForeground(new Color(13, 71, 161));

        JLabel lblMonto = new JLabel(
                String.format("TOTAL A PAGAR : $ %.2f", montoTotalCobrar),
                SwingConstants.CENTER);
        lblMonto.setFont(new Font("SansSerif", Font.BOLD, 28));
        lblMonto.setForeground(new Color(0, 119, 182));

        panelMonto.add(lblIndique);
        panelMonto.add(lblMonto);
        panelCentro.add(panelMonto, BorderLayout.NORTH);

        // Subpanel central dentro del centro: barra de progreso + etiquetas de estado.
        JPanel panelProgreso = new JPanel(new GridLayout(3, 1, 6, 6));
        panelProgreso.setOpaque(false); // Transparente: deja ver el fondo blanco de panelCentro.
        panelProgreso.setBorder(BorderFactory.createEmptyBorder(8, 20, 8, 20));

        barraProgreso = new JProgressBar();
        // setIndeterminate(true) hace que la barra se mueva de lado a lado
        // continuamente
        // porque no sabemos exactamente cuántos segundos tardará el cliente en pagar.
        barraProgreso.setIndeterminate(true);
        barraProgreso.setStringPainted(true); // Habilita mostrar texto encima de la barra.
        barraProgreso.setString("Esperando el pago");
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

        // ---------------------------------------------------------------------
        // 3. ZONA SUR (Pie del Modal): Botones de acción
        // ---------------------------------------------------------------------
        // FlowLayout.CENTER acomoda los botones en fila horizontal centrados, con 16px
        // entre ellos.
        JPanel panelSur = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 8));
        panelSur.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelSur.setBorder(BorderFactory.createEmptyBorder(2, 18, 12, 18));

        btnCancelarEspera = EstiloUI.crearBotonGrande(
                "CANCELAR COBRO QR",
                "Anula la orden en el QR y vuelve al carrito",
                EstiloUI.COLOR_BOTON_PELIGRO);
        btnCancelarEspera.setPreferredSize(new Dimension(265, 62));

        panelSur.add(btnCancelarEspera);

        // Solo cuando MP_MODO_SIMULACION=true en .env se instancia y muestra el botón de simulación.
        if (modoSimulacion) {
            btnSimularAprobacion = EstiloUI.crearBotonGrande(
                    "SIMULAR PAGO APROBADO",
                    "Prueba local del flujo sin celular",
                    EstiloUI.COLOR_BOTON_EXITO);
            btnSimularAprobacion.setPreferredSize(new Dimension(265, 62));
            panelSur.add(btnSimularAprobacion);

            btnSimularAprobacion.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    // Escritura sobre variable volatile desde el EDT; el Worker Thread la leerá en
                    // su próximo ciclo.
                    simulacionAprobadaManual = true;
                    lblEstadoPolling.setText("Acreditando pago simulado...");
                }
            });
        }

        add(panelSur, BorderLayout.SOUTH);

        // Registro de Listeners (Patrón Observer):
        // actionPerformed() se ejecuta automáticamente en el EDT cuando el usuario hace
        // clic.
        btnCancelarEspera.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                cancelarCobroYCerrar();
            }
        });
    }

    /**
     * Crea y lanza el {@link SwingWorker} que ejecuta la comunicación HTTP en
     * segundo plano.
     *
     * CICLO DE VIDA DEL SWINGWORKER:
     * workerPolling.execute() -> agenda doInBackground() en un pool de hilos
     * interno de Swing.
     * publish(msg) -> encola mensajes para que Swing llame a process(chunks) en el
     * EDT.
     * return resultado -> finaliza doInBackground() y Swing invoca automáticamente
     * a done() en el EDT.
     */
    private void iniciarSwingWorkerPolling() {
        // Se marcan 'final' para poder capturarlas dentro de la clase anónima del
        // SwingWorker.
        final int intervaloMs = ConfiguracionEnv.getPollingIntervalMs();
        final int timeoutSegundos = ConfiguracionEnv.getPollingTimeoutSeconds();
        final long inicioDialogoMs = System.currentTimeMillis();

        workerPolling = new SwingWorker<ResultadoCobroMP, String>() {

            /**
             * HILO SECUNDARIO (Worker Thread) — NO tocar componentes visuales acá.
             * Acá sí se pueden hacer peticiones HTTP y Thread.sleep sin congelar la UI.
             */
            @Override
            protected ResultadoCobroMP doInBackground() throws Exception {
                // Envía texto seguro al EDT (lo recibirá process()).
                publish("1/2 Publicando orden en el QR fijo de Mercado Pago (Instore Orders)...");
                // Llamada HTTP PUT bloqueante hacia api.mercadopago.com a través del
                // controlador.
                ResultadoCobroMP respPublicacion = controlador.publicarOrdenEnQrMercadoPago(
                        externalReference, montoTotalCobrar);

                if (respPublicacion.isError()) {
                    // En producción (!modoSimulacion), si falla la publicación retornamos el error
                    // de inmediato para alertar al cajero en done() sin esperar el timeout.
                    if (!modoSimulacion) {
                        return respPublicacion;
                    }
                    publish("AVISO: " + respPublicacion.getMensajeDetalle());
                } else {
                    publish("2/2 " + respPublicacion.getMensajeDetalle());
                }

                // Marca de tiempo inicial (epoch en milisegundos) para controlar el timeout
                // máximo.
                long inicioMs = System.currentTimeMillis();
                int intento = 0;

                // Bucle de Polling: se repite hasta que el usuario cancele (cancel(true)),
                // se apruebe el pago o se alcance el timeout.
                while (!isCancelled()) {
                    // Defensa en profundidad: exige tanto el flag de entorno como la acción manual.
                    if (modoSimulacion && simulacionAprobadaManual) {
                        return ResultadoCobroMP.aprobado(
                                externalReference,
                                "ORD-SIM-" + System.currentTimeMillis(),
                                "PAY-SIM-" + System.currentTimeMillis(),
                                montoTotalCobrar,
                                "Cobro Aprobado (Simulación local para referencia " + externalReference + ")");
                    }

                    // Calcula cuántos segundos pasaron desde que arrancó la espera.
                    long transcurridoSeg = (System.currentTimeMillis() - inicioMs) / 1000;
                    if (transcurridoSeg >= timeoutSegundos) {
                        // Corta el loop retornando un resultado de error que manejará done().
                        return ResultadoCobroMP.error(
                                externalReference,
                                "Tiempo de espera agotado (" + timeoutSegundos
                                        + " seg) sin recibir confirmación de pago.");
                    }

                    // Si la orden se publicó correctamente en MP, hace HTTP GET para consultar
                    // estado.
                    if (!respPublicacion.isError()) {
                        intento++;
                        ResultadoCobroMP estadoActual = controlador
                                .consultarEstadoCobroQrMercadoPago(externalReference, montoTotalCobrar);
                        if (estadoActual.isAprobado()) {
                            // ¡Pago acreditado! Retorna el resultado y dispara done() en el EDT.
                            return estadoActual;
                        }
                        publish("Intento #" + intento + " (" + transcurridoSeg + "s): "
                                + estadoActual.getMensajeDetalle());
                    } else {
                        publish("Modo Simulación activo (" + transcurridoSeg
                                + "s) | Presione 'Simular Pago Aprobado' o cancele.");
                    }

                    // Pausa el hilo del worker (ej. 3000 ms) para no saturar la API de Mercado Pago
                    // (rate limit).
                    // Si mientras duerme se llama a workerPolling.cancel(true), Thread.sleep lanza
                    // InterruptedException, saliendo inmediatamente de doInBackground().
                    Thread.sleep(intervaloMs);
                }

                // Si salió del while porque isCancelled() pasó a true.
                return ResultadoCobroMP.error(externalReference, "Cobro QR cancelado por el operador.");
            }

            /**
             * HILO GRÁFICO (EDT) — Se ejecuta periódicamente cuando doInBackground() llama
             * a publish().
             * Recibe una List<String> (chunks) porque Swing puede agrupar varios publish()
             * seguidos
             * si el EDT estuvo ocupado, evitando saturar el repintado de pantalla.
             */
            @Override
            protected void process(List<String> chunks) {
                if (chunks != null && !chunks.isEmpty()) {
                    long segTranscurridos = Math.max(0L, (System.currentTimeMillis() - inicioDialogoMs) / 1000L);
                    lblTiempoTranscurrido.setText("Tiempo de espera: " + segTranscurridos + " seg.");

                    // Toma solo el mensaje más reciente de la lista.
                    String ultimoMensaje = chunks.get(chunks.size() - 1);
                    lblEstadoPolling.setText(ultimoMensaje);
                    if (ultimoMensaje.startsWith("AVISO:")) {
                        lblEstadoPolling.setForeground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
                        barraProgreso.setString(modoSimulacion
                                ? "Modo Simulación Local Activo"
                                : "Error al conectar con Mercado Pago");
                    } else {
                        lblEstadoPolling.setForeground(new Color(25, 118, 210));
                        barraProgreso.setString(modoSimulacion
                                ? "Modo Simulación Local — Esperando confirmación..."
                                : "Polling activo — Consultando Merchant Orders / Pagos...");
                    }
                }
            }

            /**
             * HILO GRÁFICO (EDT) — Se ejecuta automáticamente UNA vez cuando termina
             * doInBackground().
             * Es el punto seguro para leer el resultado final con get(), mostrar alertas y
             * cerrar el diálogo.
             */
            @Override
            protected void done() {
                // Si el usuario canceló manualmente, cancelarCobroYCerrar() ya cerró la
                // ventana; no hacer nada.
                if (isCancelled()) {
                    return;
                }
                try {
                    // get() recupera el objeto ResultadoCobroMP retornado por doInBackground().
                    // Si doInBackground() lanzó una excepción no controlada, get() la envuelve en
                    // ExecutionException.
                    ResultadoCobroMP resultado = get();
                    resultadoFinal = resultado;
                    if (resultado != null && resultado.isAprobado()) {
                        cobroAprobado = true;
                        barraProgreso.setIndeterminate(false);
                        barraProgreso.setValue(100);
                        barraProgreso.setString("¡COBRO APROBADO!");
                        // dispose() destruye el diálogo modal y libera el bloqueo en
                        // VentanaNuevaVenta.setVisible(true).
                        dispose();
                    } else if (resultado != null && resultado.isError()) {
                        cobroAprobado = false;
                        // DialogoCobroQR.this referencia la instancia externa (porque estamos dentro de
                        // una clase anónima).
                        JOptionPane.showMessageDialog(
                                DialogoCobroQR.this,
                                resultado.getMensajeDetalle(),
                                "Cobro QR No Completado",
                                JOptionPane.WARNING_MESSAGE);
                        dispose();
                    }
                } catch (InterruptedException | ExecutionException ex) {
                    // Manejo defensivo si el hilo fue interrumpido o falló inesperadamente.
                    cobroAprobado = false;
                    dispose();
                }
            }
        };

        // Inicia la ejecución asíncrona del SwingWorker (NO bloquea el constructor ni
        // el EDT).
        workerPolling.execute();
    }

    /**
     * Aborta el cobro de forma limpia: detiene el Polling, limpia la orden del QR
     * en MP y cierra el diálogo.
     */
    private void cancelarCobroYCerrar() {
        cobroAprobado = false;
        if (workerPolling != null && !workerPolling.isDone()) {
            // cancel(true): marca isCancelled() = true Y envía una señal interrupt() al
            // hilo
            // para despertarlo de inmediato si estaba bloqueado en Thread.sleep().
            workerPolling.cancel(true);
        }
        // Lanza un hilo aparte (fire-and-forget) para enviar el HTTP DELETE a Mercado
        // Pago
        // sin hacer esperar al cajero antes de cerrar la ventana con dispose().
        new Thread(new Runnable() {
            @Override
            public void run() {
                controlador.cancelarOrdenQrMercadoPago();
            }
        }).start();
        dispose();
    }

    // Getters consultados por VentanaNuevaVenta justo después de que
    // setVisible(true) retorna.
    public boolean isCobroAprobado() {
        return cobroAprobado;
    }

    public ResultadoCobroMP getResultadoFinal() {
        return resultadoFinal;
    }
}
