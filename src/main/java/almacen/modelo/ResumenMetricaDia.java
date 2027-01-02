package almacen.modelo;

import java.time.LocalDate;

/**
 * Objeto de transferencia/resumen utilizado para el análisis semanal de ventas.
 */
public class ResumenMetricaDia {

    private int numeroDiaSemana;
    private String nombreDia;
    private LocalDate fecha;
    private int cantidadTickets;
    private int unidadesVendidas;
    private double montoTotal;
    private double gananciaNeta;

    public ResumenMetricaDia(int numeroDiaSemana, String nombreDia, LocalDate fecha,
                             int cantidadTickets, int unidadesVendidas, double montoTotal) {
        this(numeroDiaSemana, nombreDia, fecha, cantidadTickets, unidadesVendidas, montoTotal, 0.0);
    }

    public ResumenMetricaDia(int numeroDiaSemana, String nombreDia, LocalDate fecha,
                             int cantidadTickets, int unidadesVendidas, double montoTotal,
                             double gananciaNeta) {
        this.numeroDiaSemana = numeroDiaSemana;
        this.nombreDia = nombreDia;
        this.fecha = fecha;
        this.cantidadTickets = cantidadTickets;
        this.unidadesVendidas = unidadesVendidas;
        this.montoTotal = montoTotal;
        this.gananciaNeta = gananciaNeta;
    }

    public int getNumeroDiaSemana() {
        return numeroDiaSemana;
    }

    public void setNumeroDiaSemana(int numeroDiaSemana) {
        this.numeroDiaSemana = numeroDiaSemana;
    }

    public String getNombreDia() {
        return nombreDia;
    }

    public void setNombreDia(String nombreDia) {
        this.nombreDia = nombreDia;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha) {
        this.fecha = fecha;
    }

    public int getCantidadTickets() {
        return cantidadTickets;
    }

    public void setCantidadTickets(int cantidadTickets) {
        this.cantidadTickets = cantidadTickets;
    }

    public int getUnidadesVendidas() {
        return unidadesVendidas;
    }

    public void setUnidadesVendidas(int unidadesVendidas) {
        this.unidadesVendidas = unidadesVendidas;
    }

    public double getMontoTotal() {
        return montoTotal;
    }

    public void setMontoTotal(double montoTotal) {
        this.montoTotal = montoTotal;
    }

    public double getGananciaNeta() {
        return gananciaNeta;
    }

    public void setGananciaNeta(double gananciaNeta) {
        this.gananciaNeta = gananciaNeta;
    }
}
