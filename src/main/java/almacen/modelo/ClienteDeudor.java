package almacen.modelo;

import almacen.util.MonedaUtil;
import java.math.BigDecimal;

/**
 * Representa a un cliente registrado en el sistema de Cuentas Corrientes ("Fiado"),
 * respaldando su saldo total acumulado con {@link BigDecimal}.
 */
public class ClienteDeudor {

    private int idCliente;
    private String nombreCompleto;
    private String documentoDni;
    private String telefono;
    private String direccion;
    private boolean activo;
    private BigDecimal deudaTotalActual;
    private int cantidadTicketsPendientes;

    public ClienteDeudor() {
        this.idCliente = 0;
        this.nombreCompleto = "";
        this.documentoDni = "";
        this.telefono = "";
        this.direccion = "";
        this.activo = true;
        this.deudaTotalActual = MonedaUtil.CERO_MONEDA;
        this.cantidadTicketsPendientes = 0;
    }

    public ClienteDeudor(int idCliente, String nombreCompleto, String documentoDni,
                         String telefono, String direccion, boolean activo) {
        this.idCliente = idCliente;
        this.nombreCompleto = nombreCompleto;
        this.documentoDni = documentoDni;
        this.telefono = telefono;
        this.direccion = direccion;
        this.activo = activo;
        this.deudaTotalActual = MonedaUtil.CERO_MONEDA;
        this.cantidadTicketsPendientes = 0;
    }

    public int getIdCliente() {
        return idCliente;
    }

    public void setIdCliente(int idCliente) {
        this.idCliente = idCliente;
    }

    public String getNombreCompleto() {
        return nombreCompleto;
    }

    public void setNombreCompleto(String nombreCompleto) {
        this.nombreCompleto = nombreCompleto;
    }

    public String getDocumentoDni() {
        return documentoDni;
    }

    public void setDocumentoDni(String documentoDni) {
        this.documentoDni = documentoDni;
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public String getDireccion() {
        return direccion;
    }

    public void setDireccion(String direccion) {
        this.direccion = direccion;
    }

    public boolean isActivo() {
        return activo;
    }

    public void setActivo(boolean activo) {
        this.activo = activo;
    }

    public BigDecimal getDeudaTotalActualDecimal() {
        return deudaTotalActual;
    }

    public void setDeudaTotalActualDecimal(BigDecimal deudaTotalActual) {
        this.deudaTotalActual = MonedaUtil.redondearMoneda(deudaTotalActual);
    }

    public double getDeudaTotalActual() {
        return deudaTotalActual.doubleValue();
    }

    public void setDeudaTotalActual(double deudaTotalActual) {
        this.deudaTotalActual = MonedaUtil.redondearMoneda(deudaTotalActual);
    }

    public int getCantidadTicketsPendientes() {
        return cantidadTicketsPendientes;
    }

    public void setCantidadTicketsPendientes(int cantidadTicketsPendientes) {
        this.cantidadTicketsPendientes = cantidadTicketsPendientes;
    }

    @Override
    public String toString() {
        return nombreCompleto + (documentoDni != null && !documentoDni.isEmpty() ? " (DNI: " + documentoDni + ")" : "");
    }
}
