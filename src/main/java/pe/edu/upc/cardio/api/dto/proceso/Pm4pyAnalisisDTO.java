package pe.edu.upc.cardio.api.dto.proceso;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Pm4pyAnalisisDTO {
    private MapaProcesoDTO mapa;
    private TiemposProcesoDTO tiempos;
    private ReporteConformidadDTO conformidad;
    private FlujoTelemetriaDTO flujoTelemetria;
}
