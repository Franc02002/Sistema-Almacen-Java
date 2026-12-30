package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.PagoDeuda;
import almacen.modelo.Venta;
import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * DAO encargado de gestionar Clientes/Deudores (Cuentas Corrientes / "Fiado"),
 * consultar la deuda total acumulada y procesar transaccionalmente (ACID) los
 * pagos
 * parciales o totales en orden FIFO usando {@link BigDecimal},
 * {@code try-with-resources}
 * y {@link Statement#RETURN_GENERATED_KEYS}.
 */
public class ClienteDeudorDAO {

    // Logger es una clase que se usa para guardar todo evento anormal que puede
    // suceder durante la ejecucion del programa,
    // Reemplaza el print ya que a nivel real el usuario no mira la consola, cada
    // error queda guardado en un archivo comun por ser static y
    // luego podra revisarse ese archivo para saber que tipo de error ocurrio junto
    // con todo el stacktrace (traza de llamadas) de la funcion.
    private static final Logger LOGGER = LoggerFactory.getLogger(ClienteDeudorDAO.class);
    private final VentaDAO ventaDAO;

    public ClienteDeudorDAO() {
        this.ventaDAO = new VentaDAO();
    }

    public int insertarCliente(ClienteDeudor cliente) {
        String sql = "INSERT INTO CLIENTE_DEUDOR (nombre_completo, documento_dni, telefono, direccion, activo) "
                + "VALUES (?, ?, ?, ?, TRUE)";
        try {
            // conn es la conexion a la BD, se mantiene durante toda la ejecucion para
            // preservas las propiedades ACID
            Connection conn = ConexionBD.obtenerConexion();
            // ps precompila una plantilla de consulta SQL con signos "?" en lugar de
            // valores y devuelve un objeto PreparedStatement
            // el parametro sql es la consulta SQL que se va a ejecutar
            // Statement.RETURN_GENERATED_KEYS es un parametro que indica que se debe
            // devolver el id generado por la consulta
            // esto es util para obtener el id del cliente que se acaba de insertar
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, cliente.getNombreCompleto().trim());
                ps.setString(2, cliente.getDocumentoDni() != null ? cliente.getDocumentoDni().trim() : "");
                ps.setString(3, cliente.getTelefono() != null ? cliente.getTelefono().trim() : "");
                ps.setString(4, cliente.getDireccion() != null ? cliente.getDireccion().trim() : "");
                // executeUpdate ejecuta la sentencia y modifica la base de datos
                // Retorna 1 si actualizo o inserto
                // Retorna 0 si no se encontro coincidente para agregar/actualizar
                // Retorna N si se modifico o borro varias filas a la vez
                int filas = ps.executeUpdate();
                if (filas > 0) {
                    // Este bloque se encarga de rescatar el ID que la BD le asigno al nuevo
                    // registro para posteriormete asignarselo al objeto Cliente.
                    try (ResultSet rsKeys = ps.getGeneratedKeys()) {
                        if (rsKeys.next()) {
                            int idGenerado = rsKeys.getInt(1);
                            cliente.setIdCliente(idGenerado);
                            return idGenerado;
                        }
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al insertar cliente deudor '{}'", cliente.getNombreCompleto(), e);
        }
        // Indicador de que el alto fallo.
        return -1;
    }

    public boolean actualizarCliente(ClienteDeudor cliente) {
        String sql = "UPDATE CLIENTE_DEUDOR SET nombre_completo = ?, documento_dni = ?, "
                + "telefono = ?, direccion = ? WHERE id_cliente = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, cliente.getNombreCompleto().trim());
                ps.setString(2, cliente.getDocumentoDni() != null ? cliente.getDocumentoDni().trim() : "");
                ps.setString(3, cliente.getTelefono() != null ? cliente.getTelefono().trim() : "");
                ps.setString(4, cliente.getDireccion() != null ? cliente.getDireccion().trim() : "");
                ps.setInt(5, cliente.getIdCliente());
                return ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            LOGGER.error("Error al actualizar cliente deudor #{}", Integer.valueOf(cliente.getIdCliente()), e);
            return false;
        }
    }

    public List<ClienteDeudor> listarClientesConDeuda() {
        List<ClienteDeudor> lista = new ArrayList<>();
        String sql = "SELECT c.id_cliente, c.nombre_completo, c.documento_dni, c.telefono, c.direccion, c.activo, "
                + "COALESCE(SUM(CASE WHEN v.estado_pago = 'PENDIENTE_PAGO' THEN v.saldo_pendiente ELSE 0 END), 0) AS deuda_total, "
                + "SUM(CASE WHEN v.estado_pago = 'PENDIENTE_PAGO' AND v.saldo_pendiente > 0 THEN 1 ELSE 0 END) AS tickets_pendientes "
                + "FROM CLIENTE_DEUDOR c "
                + "LEFT JOIN VENTA v ON c.id_cliente = v.id_cliente "
                + "WHERE c.activo = TRUE "
                + "GROUP BY c.id_cliente, c.nombre_completo, c.documento_dni, c.telefono, c.direccion, c.activo "
                + "ORDER BY deuda_total DESC, c.nombre_completo ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                    ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapearClienteConDeuda(rs));
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al listar clientes con deuda", e);
        }
        return lista;
    }

    // Consulta directamente por clave primaria un cliente activo junto con su saldo
    // actual,evitando escanear toda la tabla de clientes.

    public ClienteDeudor buscarPorId(int idCliente) {
        if (idCliente <= 0) {
            return null;
        }
        String sql = "SELECT c.id_cliente, c.nombre_completo, c.documento_dni, c.telefono, c.direccion, c.activo, "
                + "COALESCE(SUM(CASE WHEN v.estado_pago = 'PENDIENTE_PAGO' THEN v.saldo_pendiente ELSE 0 END), 0) AS deuda_total, "
                + "SUM(CASE WHEN v.estado_pago = 'PENDIENTE_PAGO' AND v.saldo_pendiente > 0 THEN 1 ELSE 0 END) AS tickets_pendientes "
                + "FROM CLIENTE_DEUDOR c "
                + "LEFT JOIN VENTA v ON c.id_cliente = v.id_cliente "
                + "WHERE c.id_cliente = ? AND c.activo = TRUE "
                + "GROUP BY c.id_cliente, c.nombre_completo, c.documento_dni, c.telefono, c.direccion, c.activo";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idCliente);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return mapearClienteConDeuda(rs);
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al buscar cliente deudor #{}", Integer.valueOf(idCliente), e);
        }
        return null;
    }

    public ClienteDeudor buscarActivoPorDni(String dni, int excluirIdCliente) {
        if (dni == null || dni.trim().isEmpty()) {
            return null;
        }
        String sql = "SELECT id_cliente, nombre_completo, documento_dni, telefono, direccion, activo "
                + "FROM CLIENTE_DEUDOR "
                + "WHERE activo = TRUE AND LOWER(TRIM(documento_dni)) = LOWER(TRIM(?)) AND id_cliente <> ? "
                + "LIMIT 1";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, dni.trim());
                ps.setInt(2, excluirIdCliente);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return new ClienteDeudor(
                                rs.getInt("id_cliente"),
                                rs.getString("nombre_completo"),
                                rs.getString("documento_dni"),
                                rs.getString("telefono"),
                                rs.getString("direccion"),
                                rs.getBoolean("activo"));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al buscar cliente por DNI '{}'", dni, e);
        }
        return null;
    }

    public ClienteDeudor buscarActivoPorNombreExacto(String nombre, int excluirIdCliente) {
        if (nombre == null || nombre.trim().isEmpty()) {
            return null;
        }
        String sql = "SELECT id_cliente, nombre_completo, documento_dni, telefono, direccion, activo "
                + "FROM CLIENTE_DEUDOR "
                + "WHERE activo = TRUE AND LOWER(TRIM(nombre_completo)) = LOWER(TRIM(?)) AND id_cliente <> ? "
                + "LIMIT 1";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, nombre.trim());
                ps.setInt(2, excluirIdCliente);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return new ClienteDeudor(
                                rs.getInt("id_cliente"),
                                rs.getString("nombre_completo"),
                                rs.getString("documento_dni"),
                                rs.getString("telefono"),
                                rs.getString("direccion"),
                                rs.getBoolean("activo"));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al buscar cliente por nombre '{}'", nombre, e);
        }
        return null;
    }

    /**
     * Desactiva lógicamente a un cliente únicamente si su deuda pendiente total es
     * exactamente $0.00.
     */
    public boolean desactivarClienteSinDeuda(int idCliente) {
        if (idCliente <= 0) {
            return false;
        }
        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            String sqlDeuda = "SELECT COALESCE(SUM(saldo_pendiente), 0) AS deuda FROM VENTA "
                    + "WHERE id_cliente = ? AND estado_pago = 'PENDIENTE_PAGO' AND saldo_pendiente > 0";
            try (PreparedStatement psDeuda = conn.prepareStatement(sqlDeuda)) {
                psDeuda.setInt(1, idCliente);
                try (ResultSet rs = psDeuda.executeQuery()) {
                    if (rs.next()) {
                        BigDecimal deuda = MonedaUtil.redondearMoneda(rs.getDouble("deuda"));
                        if (deuda.compareTo(BigDecimal.ZERO) > 0) {
                            conn.rollback();
                            conn.setAutoCommit(true);
                            return false;
                        }
                    }
                }
            }

            int filas;
            try (PreparedStatement psBaja = conn.prepareStatement(
                    "UPDATE CLIENTE_DEUDOR SET activo = FALSE WHERE id_cliente = ? AND activo = TRUE")) {
                psBaja.setInt(1, idCliente);
                filas = psBaja.executeUpdate();
            }

            conn.commit();
            conn.setAutoCommit(true);
            return filas > 0;
        } catch (SQLException e) {
            LOGGER.error("Error al dar de baja cliente #{}", Integer.valueOf(idCliente), e);
            if (conn != null) {
                try {
                    conn.rollback();
                    conn.setAutoCommit(true);
                } catch (SQLException exRoll) {
                    LOGGER.error("Error en rollback de baja de cliente", exRoll);
                }
            }
            return false;
        }
    }

    public List<Venta> listarTicketsPendientesPorCliente(int idCliente) {
        List<Venta> tickets = new ArrayList<>();
        String sql = "SELECT id_venta, fecha_hora, monto_total, cantidad_items, "
                + "metodo_pago, estado_pago, id_cliente, saldo_pendiente "
                + "FROM VENTA "
                + "WHERE id_cliente = ? AND estado_pago = 'PENDIENTE_PAGO' AND saldo_pendiente > 0 "
                + "ORDER BY fecha_hora ASC, id_venta ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            Map<Integer, Venta> mapaPorId = new HashMap<>();
            List<Integer> ids = new ArrayList<>();

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idCliente);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Venta v = new Venta();
                        v.setIdVenta(rs.getInt("id_venta"));
                        v.setFechaHora(rs.getTimestamp("fecha_hora"));
                        v.setMontoTotalDecimal(MonedaUtil.redondearMoneda(rs.getDouble("monto_total")));
                        v.setCantidadItems(rs.getInt("cantidad_items"));
                        v.setMetodoPago(rs.getString("metodo_pago"));
                        v.setEstadoPago(rs.getString("estado_pago"));
                        v.setIdCliente(Integer.valueOf(rs.getInt("id_cliente")));
                        v.setSaldoPendienteDecimal(MonedaUtil.redondearMoneda(rs.getDouble("saldo_pendiente")));
                        tickets.add(v);
                        Integer key = Integer.valueOf(v.getIdVenta());
                        mapaPorId.put(key, v);
                        ids.add(key);
                    }
                }
            }

            ventaDAO.cargarDetallesEnLote(conn, ids, mapaPorId);
        } catch (SQLException e) {
            LOGGER.error("Error al listar tickets pendientes del cliente #{}", Integer.valueOf(idCliente), e);
        }
        return tickets;
    }

    public List<PagoDeuda> listarHistorialPagosCliente(int idCliente) {
        List<PagoDeuda> pagos = new ArrayList<>();
        String sql = "SELECT p.id_pago, p.id_cliente, c.nombre_completo, p.fecha_hora, "
                + "p.monto_entregado, p.metodo_pago, p.saldo_anterior, p.saldo_restante, p.observacion "
                + "FROM PAGO_DEUDA p "
                + "INNER JOIN CLIENTE_DEUDOR c ON p.id_cliente = c.id_cliente "
                + "WHERE p.id_cliente = ? "
                + "ORDER BY p.fecha_hora DESC, p.id_pago DESC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idCliente);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        PagoDeuda pago = new PagoDeuda();
                        pago.setIdPago(rs.getInt("id_pago"));
                        pago.setIdCliente(rs.getInt("id_cliente"));
                        pago.setNombreCliente(rs.getString("nombre_completo"));
                        pago.setFechaHora(rs.getTimestamp("fecha_hora"));
                        pago.setMontoEntregadoDecimal(MonedaUtil.redondearMoneda(rs.getDouble("monto_entregado")));
                        pago.setMetodoPago(rs.getString("metodo_pago"));
                        pago.setSaldoAnteriorDecimal(MonedaUtil.redondearMoneda(rs.getDouble("saldo_anterior")));
                        pago.setSaldoRestanteDecimal(MonedaUtil.redondearMoneda(rs.getDouble("saldo_restante")));
                        pago.setObservacion(rs.getString("observacion"));
                        pagos.add(pago);
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al listar historial de pagos del cliente #{}", Integer.valueOf(idCliente), e);
        }
        return pagos;
    }

    /**
     * Registra un pago parcial o total sobre la deuda de un cliente de forma
     * transaccional (ACID)
     * utilizando aritmética decimal exacta ({@link BigDecimal}) e imputación FIFO.
     */
    public PagoDeuda registrarPagoParcialTransaccional(int idCliente, double montoEntregado,
            String metodoPago, String notaAdicional) {
        return registrarPagoParcialTransaccional(idCliente, montoEntregado, metodoPago, notaAdicional, null, "");
    }

    public PagoDeuda registrarPagoParcialTransaccional(int idCliente, double montoEntregado,
            String metodoPago, String notaAdicional, Integer idTurno, String usuarioNombre) {
        if (Double.isNaN(montoEntregado) || Double.isInfinite(montoEntregado) || montoEntregado <= 0) {
            return null;
        }
        BigDecimal montoRedondeado = MonedaUtil.redondearMoneda(montoEntregado);
        if (montoRedondeado.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }

        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            String sqlTickets = "SELECT id_venta, saldo_pendiente FROM VENTA "
                    + "WHERE id_cliente = ? AND estado_pago = 'PENDIENTE_PAGO' AND saldo_pendiente > 0 "
                    + "ORDER BY fecha_hora ASC, id_venta ASC";

            List<Integer> idsTickets = new ArrayList<>();
            List<BigDecimal> saldosTickets = new ArrayList<>();
            BigDecimal deudaTotalAnterior = MonedaUtil.CERO_MONEDA;

            try (PreparedStatement psTickets = conn.prepareStatement(sqlTickets)) {
                psTickets.setInt(1, idCliente);
                try (ResultSet rs = psTickets.executeQuery()) {
                    while (rs.next()) {
                        int idV = rs.getInt("id_venta");
                        BigDecimal saldoV = MonedaUtil.redondearMoneda(rs.getDouble("saldo_pendiente"));
                        if (saldoV.compareTo(BigDecimal.ZERO) > 0) {
                            idsTickets.add(Integer.valueOf(idV));
                            saldosTickets.add(saldoV);
                            deudaTotalAnterior = deudaTotalAnterior.add(saldoV);
                        }
                    }
                }
            }

            if (deudaTotalAnterior.compareTo(BigDecimal.ZERO) <= 0
                    || montoRedondeado.compareTo(deudaTotalAnterior) > 0) {
                conn.rollback();
                conn.setAutoCommit(true);
                return null;
            }

            BigDecimal remanentePorAplicar = montoRedondeado;
            List<Integer> ticketsImputados = new ArrayList<>();
            List<BigDecimal> montosAplicados = new ArrayList<>();
            StringBuilder sbDetalleImputacion = new StringBuilder();

            String sqlUpdateTicket = "UPDATE VENTA SET saldo_pendiente = ?, estado_pago = ? WHERE id_venta = ?";
            try (PreparedStatement psUpdTicket = conn.prepareStatement(sqlUpdateTicket)) {
                for (int i = 0; i < idsTickets.size(); i++) {
                    if (remanentePorAplicar.compareTo(BigDecimal.ZERO) <= 0) {
                        break;
                    }
                    int idVentaActual = idsTickets.get(i).intValue();
                    BigDecimal saldoTicketActual = saldosTickets.get(i);

                    BigDecimal aplicarEnEsteTicket = remanentePorAplicar.min(saldoTicketActual);
                    BigDecimal nuevoSaldoTicket = MonedaUtil.redondearMoneda(
                            saldoTicketActual.subtract(aplicarEnEsteTicket));

                    String nuevoEstadoTicket = "PENDIENTE_PAGO";
                    if (nuevoSaldoTicket.compareTo(BigDecimal.ZERO) <= 0) {
                        nuevoSaldoTicket = MonedaUtil.CERO_MONEDA;
                        nuevoEstadoTicket = "PAGADA";
                    }

                    psUpdTicket.setDouble(1, nuevoSaldoTicket.doubleValue());
                    psUpdTicket.setString(2, nuevoEstadoTicket);
                    psUpdTicket.setInt(3, idVentaActual);
                    psUpdTicket.executeUpdate();

                    ticketsImputados.add(Integer.valueOf(idVentaActual));
                    montosAplicados.add(aplicarEnEsteTicket);

                    if (sbDetalleImputacion.length() > 0) {
                        sbDetalleImputacion.append("; ");
                    }
                    sbDetalleImputacion.append("Ticket #").append(idVentaActual)
                            .append(": -$").append(String.format("%.2f", aplicarEnEsteTicket.doubleValue()));
                    if ("PAGADA".equals(nuevoEstadoTicket)) {
                        sbDetalleImputacion.append(" (SALDADO)");
                    } else {
                        sbDetalleImputacion.append(" (Resta $")
                                .append(String.format("%.2f", nuevoSaldoTicket.doubleValue()))
                                .append(")");
                    }

                    remanentePorAplicar = MonedaUtil.redondearMoneda(
                            remanentePorAplicar.subtract(aplicarEnEsteTicket));
                }
            }

            BigDecimal saldoTotalRestante = MonedaUtil.maximoCeroMoneda(
                    deudaTotalAnterior.subtract(montoRedondeado));

            String observacionFinal = sbDetalleImputacion.toString();
            if (notaAdicional != null && !notaAdicional.trim().isEmpty()) {
                observacionFinal = notaAdicional.trim() + " | " + observacionFinal;
            }
            if (observacionFinal.length() > 245) {
                observacionFinal = observacionFinal.substring(0, 245);
            }

            Timestamp ahora = new Timestamp(System.currentTimeMillis());
            String medio = (metodoPago != null && !metodoPago.trim().isEmpty()) ? metodoPago.trim() : "EFECTIVO";
            int idPagoGenerado = -1;

            String sqlInsertPago = "INSERT INTO PAGO_DEUDA (id_cliente, fecha_hora, monto_entregado, metodo_pago, "
                    + "saldo_anterior, saldo_restante, observacion, id_turno, usuario_nombre) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement psPago = conn.prepareStatement(sqlInsertPago, Statement.RETURN_GENERATED_KEYS)) {
                psPago.setInt(1, idCliente);
                psPago.setTimestamp(2, ahora);
                psPago.setDouble(3, montoRedondeado.doubleValue());
                psPago.setString(4, medio);
                psPago.setDouble(5, deudaTotalAnterior.doubleValue());
                psPago.setDouble(6, saldoTotalRestante.doubleValue());
                psPago.setString(7, observacionFinal);
                if (idTurno != null && idTurno.intValue() > 0) {
                    psPago.setInt(8, idTurno.intValue());
                } else {
                    psPago.setNull(8, java.sql.Types.INTEGER);
                }
                psPago.setString(9, usuarioNombre != null ? usuarioNombre.trim() : "");
                psPago.executeUpdate();

                try (ResultSet rsKeys = psPago.getGeneratedKeys()) {
                    if (rsKeys.next()) {
                        idPagoGenerado = rsKeys.getInt(1);
                    }
                }
            }

            if (idPagoGenerado <= 0) {
                conn.rollback();
                conn.setAutoCommit(true);
                return null;
            }

            String sqlImp = "INSERT INTO IMPUTACION_PAGO_TICKET (id_pago, id_venta, monto_aplicado) VALUES (?, ?, ?)";
            try (PreparedStatement psImp = conn.prepareStatement(sqlImp)) {
                for (int i = 0; i < ticketsImputados.size(); i++) {
                    psImp.setInt(1, idPagoGenerado);
                    psImp.setInt(2, ticketsImputados.get(i).intValue());
                    psImp.setDouble(3, montosAplicados.get(i).doubleValue());
                    psImp.executeUpdate();
                }
            }

            conn.commit();
            conn.setAutoCommit(true);

            PagoDeuda recibo = new PagoDeuda();
            recibo.setIdPago(idPagoGenerado);
            recibo.setIdCliente(idCliente);
            recibo.setFechaHora(ahora);
            recibo.setMontoEntregadoDecimal(montoRedondeado);
            recibo.setMetodoPago(medio);
            recibo.setSaldoAnteriorDecimal(deudaTotalAnterior);
            recibo.setSaldoRestanteDecimal(saldoTotalRestante);
            recibo.setObservacion(observacionFinal);
            return recibo;

        } catch (SQLException e) {
            LOGGER.error("Error en transacción de pago parcial del cliente #{}", Integer.valueOf(idCliente), e);
            if (conn != null) {
                try {
                    conn.rollback();
                    conn.setAutoCommit(true);
                } catch (SQLException exRoll) {
                    LOGGER.error("Error en rollback de pago parcial", exRoll);
                }
            }
            return null;
        }
    }

    private ClienteDeudor mapearClienteConDeuda(ResultSet rs) throws SQLException {
        ClienteDeudor c = new ClienteDeudor(
                rs.getInt("id_cliente"),
                rs.getString("nombre_completo"),
                rs.getString("documento_dni"),
                rs.getString("telefono"),
                rs.getString("direccion"),
                rs.getBoolean("activo"));
        c.setDeudaTotalActualDecimal(MonedaUtil.redondearMoneda(rs.getDouble("deuda_total")));
        c.setCantidadTicketsPendientes(rs.getInt("tickets_pendientes"));
        return c;
    }
}
