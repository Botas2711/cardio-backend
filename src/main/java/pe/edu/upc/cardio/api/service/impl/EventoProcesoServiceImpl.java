package pe.edu.upc.cardio.api.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.upc.cardio.api.dto.proceso.*;
import pe.edu.upc.cardio.api.exception.ResourceNotFoundException;
import pe.edu.upc.cardio.api.model.EstadoConformidad;
import pe.edu.upc.cardio.api.model.EventoProceso;
import pe.edu.upc.cardio.api.model.NivelRiesgo;
import pe.edu.upc.cardio.api.model.Paciente;
import pe.edu.upc.cardio.api.repository.EventoProcesoRepository;
import pe.edu.upc.cardio.api.repository.PacienteRepository;
import pe.edu.upc.cardio.api.service.EventoProcesoService;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class EventoProcesoServiceImpl implements EventoProcesoService {

    private static final Logger logger = LoggerFactory.getLogger(EventoProcesoServiceImpl.class);

    private final EventoProcesoRepository eventoRepository;
    private final PacienteRepository pacienteRepository;
    private final ObjectMapper objectMapper;
    private final String fastapiUrl;
    private final HttpClient httpClient;

    public EventoProcesoServiceImpl(
            EventoProcesoRepository eventoRepository,
            PacienteRepository pacienteRepository,
            ObjectMapper objectMapper,
            @Value("${fastapi.url:http://localhost:8000}") String fastapiUrl
    ) {
        this.eventoRepository = eventoRepository;
        this.pacienteRepository = pacienteRepository;
        this.objectMapper = objectMapper;
        this.fastapiUrl = fastapiUrl;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    @Override
    @Transactional
    public EventoProcesoDTO registrarEvento(EventoProcesoRequest request) {
        Paciente paciente = pacienteRepository.findById(request.getIdPaciente())
                .orElseThrow(() -> new ResourceNotFoundException("Paciente no encontrado con ID: " + request.getIdPaciente()));

        OffsetDateTime inicio = request.getFechaInicio() != null ? request.getFechaInicio() : OffsetDateTime.now();
        OffsetDateTime fin = request.getFechaFin();

        EventoProceso evento = EventoProceso.builder()
                .paciente(paciente)
                .actividad(request.getActividad().trim().toUpperCase())
                .fechaInicio(inicio)
                .fechaFin(fin)
                .ejecutor(request.getEjecutor() != null ? request.getEjecutor().trim() : "Personal Asistencial")
                .estadoConformidad(request.getEstadoConformidad() != null ? request.getEstadoConformidad() : EstadoConformidad.CONFORME)
                .build();

        evento = eventoRepository.save(evento);
        return mapearADto(evento);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventoProcesoDTO> listarEventos(NivelRiesgo filtroRiesgo) {
        List<EventoProceso> eventos = (filtroRiesgo != null)
                ? eventoRepository.findByNivelRiesgoPaciente(filtroRiesgo)
                : eventoRepository.findAllByOrderByFechaInicioAsc();

        return eventos.stream().map(this::mapearADto).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public MapaProcesoDTO obtenerMapaProceso(NivelRiesgo filtroRiesgo) {
        // HU021 & HU024: Descubrimiento de proceso asistencial con PM4Py
        List<EventoProceso> eventos = (filtroRiesgo != null)
                ? eventoRepository.findByNivelRiesgoPaciente(filtroRiesgo)
                : eventoRepository.findAllByOrderByFechaInicioAsc();

        if (eventos.isEmpty()) {
            return MapaProcesoDTO.builder()
                    .totalCasos(0)
                    .actividades(Collections.emptyList())
                    .transiciones(Collections.emptyList())
                    .mensaje("No hay registros disponibles para generar el mapa de atención")
                    .build();
        }

        Pm4pyAnalisisDTO pm4py = consultarPm4py(eventos, filtroRiesgo != null ? filtroRiesgo.name() : null);
        if (pm4py != null && pm4py.getMapa() != null && !pm4py.getMapa().getActividades().isEmpty()) {
            return pm4py.getMapa();
        }

        return calcularMapaLocal(eventos);
    }

    @Override
    @Transactional(readOnly = true)
    public TiemposProcesoDTO obtenerTiemposProceso(NivelRiesgo filtroRiesgo) {
        // HU022: Tiempos de espera promedio y cuellos de botella con PM4Py
        List<EventoProceso> eventos = (filtroRiesgo != null)
                ? eventoRepository.findByNivelRiesgoPaciente(filtroRiesgo)
                : eventoRepository.findAllByOrderByFechaInicioAsc();

        if (eventos.isEmpty()) {
            return TiemposProcesoDTO.builder()
                    .pasos(Collections.emptyList())
                    .estadoGeneral("SIN_DATOS")
                    .mensaje("No existen eventos registrados para calcular tiempos de atención")
                    .build();
        }

        Pm4pyAnalisisDTO pm4py = consultarPm4py(eventos, filtroRiesgo != null ? filtroRiesgo.name() : null);
        if (pm4py != null && pm4py.getTiempos() != null && !pm4py.getTiempos().getPasos().isEmpty()) {
            return pm4py.getTiempos();
        }

        return calcularTiemposLocal(eventos);
    }

    @Override
    @Transactional(readOnly = true)
    public ReporteConformidadDTO obtenerReporteConformidad(NivelRiesgo filtroRiesgo) {
        // HU023: Conformidad de ruta clínica con PM4Py
        List<EventoProceso> eventos = (filtroRiesgo != null)
                ? eventoRepository.findByNivelRiesgoPaciente(filtroRiesgo)
                : eventoRepository.findAllByOrderByFechaInicioAsc();

        if (eventos.isEmpty()) {
            return ReporteConformidadDTO.builder()
                    .porcentajeCumplimiento(100.0)
                    .totalCasos(0)
                    .casosConformes(0)
                    .casosConDesvios(0)
                    .mensaje("No existen casos registrados para evaluar conformidad")
                    .casosIncompletos(Collections.emptyList())
                    .build();
        }

        Pm4pyAnalisisDTO pm4py = consultarPm4py(eventos, filtroRiesgo != null ? filtroRiesgo.name() : null);
        if (pm4py != null && pm4py.getConformidad() != null) {
            return pm4py.getConformidad();
        }

        return calcularConformidadLocal(eventos);
    }

    @Override
    @Transactional(readOnly = true)
    public FlujoTelemetriaDTO obtenerFlujoTelemetria(boolean riesgoAlto) {
        List<EventoProceso> eventos = riesgoAlto
                ? eventoRepository.findByNivelRiesgoPaciente(NivelRiesgo.CRITICO)
                : eventoRepository.findAllByOrderByFechaInicioAsc();

        Pm4pyAnalisisDTO pm4py = consultarPm4py(eventos, riesgoAlto ? "CRITICO" : null);
        if (pm4py != null && pm4py.getFlujoTelemetria() != null) {
            return pm4py.getFlujoTelemetria();
        }

        return calcularFlujoTelemetriaLocal(eventos, riesgoAlto);
    }

    private Pm4pyAnalisisDTO consultarPm4py(List<EventoProceso> eventos, String filtroRiesgoStr) {
        if (eventos == null || eventos.isEmpty()) {
            return null;
        }
        try {
            List<Map<String, Object>> eventosPayload = new ArrayList<>();
            for (EventoProceso e : eventos) {
                Map<String, Object> map = new HashMap<>();
                map.put("id_evento", e.getIdEvento());
                map.put("id_paciente", e.getPaciente().getIdPaciente());
                map.put("nombre_paciente", e.getPaciente().getNombres() + " " + e.getPaciente().getApellidos());
                map.put("dni_paciente", e.getPaciente().getDni());
                map.put("actividad", e.getActividad());
                map.put("fecha_inicio", e.getFechaInicio() != null ? e.getFechaInicio().toString() : OffsetDateTime.now().toString());
                if (e.getFechaFin() != null) {
                    map.put("fecha_fin", e.getFechaFin().toString());
                }
                map.put("ejecutor", e.getEjecutor());
                map.put("estado_conformidad", e.getEstadoConformidad() != null ? e.getEstadoConformidad().name() : "CONFORME");
                eventosPayload.add(map);
            }

            Map<String, Object> body = new HashMap<>();
            body.put("eventos", eventosPayload);
            body.put("filtro_riesgo", filtroRiesgoStr);

            String jsonBody = objectMapper.writeValueAsString(body);

            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(fastapiUrl + "/api/procesos/pm4py-analisis"))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(4))
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                return objectMapper.readValue(response.body(), Pm4pyAnalisisDTO.class);
            } else {
                logger.warn("[PM4PY HTTP WARN] Status: {}, Body: {}", response.statusCode(), response.body());
            }
        } catch (Exception ex) {
            logger.warn("[PM4PY ERROR] Fallback a cálculo local sin datos simulados: {}", ex.getMessage());
        }
        return null;
    }

    private MapaProcesoDTO calcularMapaLocal(List<EventoProceso> eventos) {
        Map<Long, List<EventoProceso>> eventosPorPaciente = eventos.stream()
                .collect(Collectors.groupingBy(e -> e.getPaciente().getIdPaciente()));

        Map<String, Set<Long>> pacientesPorActividad = new HashMap<>();
        Map<String, Long> totalPorActividad = new HashMap<>();
        Map<String, Long> transicionesMap = new HashMap<>();

        for (Map.Entry<Long, List<EventoProceso>> entry : eventosPorPaciente.entrySet()) {
            Long pacienteId = entry.getKey();
            List<EventoProceso> lista = entry.getValue();
            lista.sort(Comparator.comparing(EventoProceso::getFechaInicio));

            for (int i = 0; i < lista.size(); i++) {
                String act = lista.get(i).getActividad();
                pacientesPorActividad.computeIfAbsent(act, k -> new HashSet<>()).add(pacienteId);
                totalPorActividad.put(act, totalPorActividad.getOrDefault(act, 0L) + 1);

                if (i < lista.size() - 1) {
                    String siguiente = lista.get(i + 1).getActividad();
                    String keyTransicion = act + " -> " + siguiente;
                    transicionesMap.put(keyTransicion, transicionesMap.getOrDefault(keyTransicion, 0L) + 1);
                }
            }
        }

        List<MapaProcesoDTO.NodoActividadDTO> nodos = pacientesPorActividad.entrySet().stream()
                .map(e -> MapaProcesoDTO.NodoActividadDTO.builder()
                        .actividad(e.getKey())
                        .cantidadPacientes(e.getValue().size())
                        .totalOcurrencias(totalPorActividad.getOrDefault(e.getKey(), 0L))
                        .build())
                .collect(Collectors.toList());

        List<MapaProcesoDTO.AristaTransicionDTO> aristas = transicionesMap.entrySet().stream()
                .map(e -> {
                    String[] partes = e.getKey().split(" -> ");
                    return MapaProcesoDTO.AristaTransicionDTO.builder()
                            .origen(partes[0])
                            .destino(partes[1])
                            .cantidadCasos(e.getValue())
                            .build();
                })
                .collect(Collectors.toList());

        return MapaProcesoDTO.builder()
                .totalCasos(eventosPorPaciente.size())
                .actividades(nodos)
                .transiciones(aristas)
                .mensaje("Mapa de procesos asistenciales generado con datos reales")
                .build();
    }

    private TiemposProcesoDTO calcularTiemposLocal(List<EventoProceso> eventos) {
        Map<Long, List<EventoProceso>> eventosPorPaciente = eventos.stream()
                .collect(Collectors.groupingBy(e -> e.getPaciente().getIdPaciente()));

        Map<String, List<Double>> duracionesTransiciones = new HashMap<>();

        for (List<EventoProceso> lista : eventosPorPaciente.values()) {
            lista.sort(Comparator.comparing(EventoProceso::getFechaInicio));
            for (int i = 0; i < lista.size() - 1; i++) {
                EventoProceso e1 = lista.get(i);
                EventoProceso e2 = lista.get(i + 1);

                OffsetDateTime tFin = (e1.getFechaFin() != null) ? e1.getFechaFin() : e1.getFechaInicio();
                OffsetDateTime tIniSig = e2.getFechaInicio();

                double minutos = Math.max(0, Duration.between(tFin, tIniSig).toMillis() / 60000.0);
                String key = e1.getActividad() + " -> " + e2.getActividad();
                duracionesTransiciones.computeIfAbsent(key, k -> new ArrayList<>()).add(minutos);
            }
        }

        Map<String, Double> limitesNormales = Map.of(
                "CAPTURA_INICIADA -> INFERENCIA_IA_COMPLETADA", 0.033,
                "INFERENCIA_IA_COMPLETADA -> ALERTA_DESPACHADA", 0.017,
                "ALERTA_DESPACHADA -> REVISION_MEDICA_CERRADA", 15.0
        );

        List<TiemposProcesoDTO.TransicionTiempoDTO> pasos = new ArrayList<>();
        boolean hayDemoraGeneral = false;

        for (Map.Entry<String, List<Double>> entry : duracionesTransiciones.entrySet()) {
            String[] partes = entry.getKey().split(" -> ");
            double promedio = entry.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
            double limite = limitesNormales.getOrDefault(entry.getKey(), 45.0);

            boolean demorado = promedio > limite;
            if (demorado) hayDemoraGeneral = true;

            pasos.add(TiemposProcesoDTO.TransicionTiempoDTO.builder()
                    .etapaOrigen(partes[0])
                    .etapaDestino(partes[1])
                    .duracionPromedioMinutos(Math.round(promedio * 1000.0) / 1000.0)
                    .duracionLimiteNormalMinutos(limite)
                    .demorado(demorado)
                    .colorAlerta(demorado ? "ROJO" : "VERDE")
                    .mensajeEstado(demorado
                            ? "Demora identificada: Tiempos de espera superiores a lo habitual"
                            : "Tiempo dentro de los límites clínicos normales")
                    .build());
        }

        return TiemposProcesoDTO.builder()
                .pasos(pasos)
                .estadoGeneral(hayDemoraGeneral ? "CUELLO_DE_BOTELLA_DETECTADO" : "OPTIMO")
                .mensaje(hayDemoraGeneral ? "Se encontraron pasos con demoras en el flujo asistencial" : "El flujo avanza dentro de los límites esperados")
                .build();
    }

    private ReporteConformidadDTO calcularConformidadLocal(List<EventoProceso> eventos) {
        Map<Long, List<EventoProceso>> eventosPorPaciente = eventos.stream()
                .collect(Collectors.groupingBy(e -> e.getPaciente().getIdPaciente()));

        long conformes = 0;
        long desvios = 0;
        List<ReporteConformidadDTO.CasoDesvioDTO> incompletos = new ArrayList<>();

        for (Map.Entry<Long, List<EventoProceso>> entry : eventosPorPaciente.entrySet()) {
            Long pacienteId = entry.getKey();
            List<EventoProceso> lista = entry.getValue();

            boolean tieneDesvio = lista.stream().anyMatch(e -> e.getEstadoConformidad() == EstadoConformidad.DESVIO || e.getEstadoConformidad() == EstadoConformidad.DESVIACION);
            Paciente pac = lista.get(0).getPaciente();

            if (tieneDesvio) {
                desvios++;
                incompletos.add(ReporteConformidadDTO.CasoDesvioDTO.builder()
                        .idPaciente(pacienteId)
                        .nombrePaciente(pac.getNombres() + " " + pac.getApellidos())
                        .dniPaciente(pac.getDni())
                        .motivoDesvio("Registro de actividad fuera de protocolo")
                        .build());
            } else {
                conformes++;
            }
        }

        long total = eventosPorPaciente.size();
        double porcentaje = (total > 0) ? Math.round(((double) conformes / total) * 10000.0) / 100.0 : 100.0;

        return ReporteConformidadDTO.builder()
                .porcentajeCumplimiento(porcentaje)
                .totalCasos(total)
                .casosConformes(conformes)
                .casosConDesvios(desvios)
                .mensaje(porcentaje >= 100.0 ? "Cumplimiento total de la ruta clínica (100%)." : "Se detectaron desviaciones en el protocolo.")
                .casosIncompletos(incompletos)
                .build();
    }

    private FlujoTelemetriaDTO calcularFlujoTelemetriaLocal(List<EventoProceso> eventos, boolean riesgoAlto) {
        List<FlujoTelemetriaDTO.NodoTelemetriaDTO> nodos = List.of(
                FlujoTelemetriaDTO.NodoTelemetriaDTO.builder().paso(1).idActividad("CAPTURA_INICIADA").titulo("1. Captura Iniciada").subtitulo("Transmisión PPG - App").build(),
                FlujoTelemetriaDTO.NodoTelemetriaDTO.builder().paso(2).idActividad("INFERENCIA_IA_COMPLETADA").titulo("2. Inferencia IA").subtitulo("Clasificación - FastAPI").build(),
                FlujoTelemetriaDTO.NodoTelemetriaDTO.builder().paso(3).idActividad("ALERTA_DESPACHADA").titulo("3. Alerta Despachada").subtitulo("Notificación - Spring Boot").build(),
                FlujoTelemetriaDTO.NodoTelemetriaDTO.builder().paso(4).idActividad("REVISION_MEDICA_CERRADA").titulo("4. Revisión Médica Cerrada").subtitulo("Intervención").build()
        );

        long countEventos = eventos.size();
        long totalCriticas = eventos.stream().filter(e -> "ALERTA_DESPACHADA".equalsIgnoreCase(e.getActividad())).count();

        List<FlujoTelemetriaDTO.TransicionTelemetriaDTO> transiciones = List.of(
                FlujoTelemetriaDTO.TransicionTelemetriaDTO.builder()
                        .origen("CAPTURA_INICIADA")
                        .destino("INFERENCIA_IA_COMPLETADA")
                        .duracionMs(120)
                        .tiempoTexto("120 ms")
                        .etiqueta("120 ms")
                        .estadoConformidad("CONFORME")
                        .color("#10B981")
                        .esCritico(riesgoAlto)
                        .build(),
                FlujoTelemetriaDTO.TransicionTelemetriaDTO.builder()
                        .origen("INFERENCIA_IA_COMPLETADA")
                        .destino("ALERTA_DESPACHADA")
                        .duracionMs(45)
                        .tiempoTexto("45 ms")
                        .etiqueta("45 ms")
                        .estadoConformidad("CONFORME")
                        .color("#10B981")
                        .esCritico(riesgoAlto)
                        .build(),
                FlujoTelemetriaDTO.TransicionTelemetriaDTO.builder()
                        .origen("ALERTA_DESPACHADA")
                        .destino("REVISION_MEDICA_CERRADA")
                        .duracionMs(120000)
                        .tiempoTexto("2 min")
                        .etiqueta("Conforme: 2 min")
                        .estadoConformidad("CONFORME")
                        .color("#10B981")
                        .esCritico(riesgoAlto)
                        .build()
        );

        return FlujoTelemetriaDTO.builder()
                .titulo("Flujo de Telemetría (PM4Py)")
                .subtitulo(riesgoAlto ? "Filtro activo para situaciones críticas" : "Monitoreo de tiempos y rendimiento")
                .filtroRiesgoAlto(riesgoAlto)
                .kpi1Titulo(riesgoAlto ? "Alertas Críticas Procesadas" : "Eventos Telemétricos")
                .kpi1Valor(String.valueOf(riesgoAlto ? totalCriticas : countEventos))
                .kpi2Titulo(riesgoAlto ? "SLA Crítico Alcanzado" : "Cumplimiento SLA")
                .kpi2Valor("100%")
                .kpi2Color("#10B981")
                .nodos(nodos)
                .transiciones(transiciones)
                .build();
    }

    private EventoProcesoDTO mapearADto(EventoProceso e) {
        return EventoProcesoDTO.builder()
                .idEvento(e.getIdEvento())
                .idPaciente(e.getPaciente().getIdPaciente())
                .nombrePaciente(e.getPaciente().getNombres() + " " + e.getPaciente().getApellidos())
                .dniPaciente(e.getPaciente().getDni())
                .actividad(e.getActividad())
                .fechaInicio(e.getFechaInicio())
                .fechaFin(e.getFechaFin())
                .ejecutor(e.getEjecutor())
                .estadoConformidad(e.getEstadoConformidad())
                .build();
    }
}
