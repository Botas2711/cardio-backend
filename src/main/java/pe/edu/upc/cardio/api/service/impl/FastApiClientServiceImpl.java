package pe.edu.upc.cardio.api.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pe.edu.upc.cardio.api.dto.fastapi.FastApiPredictRequest;
import pe.edu.upc.cardio.api.dto.fastapi.FastApiPredictResponse;
import pe.edu.upc.cardio.api.model.Paciente;
import pe.edu.upc.cardio.api.service.FastApiClientService;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Service
public class FastApiClientServiceImpl implements FastApiClientService {

    private static final Logger logger = LoggerFactory.getLogger(FastApiClientServiceImpl.class);

    private final String fastapiUrl;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public FastApiClientServiceImpl(@Value("${fastapi.url:http://localhost:8000}") String fastapiUrl,
                                    ObjectMapper objectMapper) {
        this.fastapiUrl = fastapiUrl;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        this.objectMapper = objectMapper;
    }

    @Override
    public FastApiPredictResponse predecirRiesgo(FastApiPredictRequest request, Paciente paciente) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("heart_rate", request.getPulsoPpm());
            payload.put("pulso_ppm", request.getPulsoPpm());
            payload.put("ppm", request.getPulsoPpm());
            payload.put("age", request.getEdad());
            payload.put("edad", request.getEdad());
            payload.put("sex", request.getSexo());
            payload.put("sexo", request.getSexo());
            payload.put("bmi", request.getImc());
            payload.put("imc", request.getImc());
            payload.put("peso_kg", request.getPesoKg());
            payload.put("talla_cm", request.getTallaCm());
            payload.put("diabetes", Boolean.TRUE.equals(request.getDiabetes()));
            payload.put("family_history", Boolean.TRUE.equals(request.getAntecedentesCv()));
            payload.put("antecedentes_cv", Boolean.TRUE.equals(request.getAntecedentesCv()));
            payload.put("smoking", Boolean.TRUE.equals(request.getTabaquismo()));
            payload.put("tabaquismo", Boolean.TRUE.equals(request.getTabaquismo()));
            payload.put("obesity", Boolean.TRUE.equals(request.getObesidad()));
            payload.put("obesidad", Boolean.TRUE.equals(request.getObesidad()));
            payload.put("alcohol_consumption", Boolean.TRUE.equals(request.getConsumoAlcohol()));
            payload.put("alcoholismo", Boolean.TRUE.equals(request.getConsumoAlcohol()));
            payload.put("hipertension", Boolean.TRUE.equals(request.getHipertension()));
            payload.put("acv", Boolean.TRUE.equals(request.getAcv()));

            String jsonPayload = objectMapper.writeValueAsString(payload);
            logger.info("Enviando vector clínico al modelo FastAPI (/api/predict): {}", jsonPayload);

            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(this.fastapiUrl + "/api/predict"))
                    .version(HttpClient.Version.HTTP_1_1)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(5))
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> httpResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (httpResponse.statusCode() == 200 && httpResponse.body() != null && !httpResponse.body().isBlank()) {
                FastApiPredictResponse response = objectMapper.readValue(httpResponse.body(), FastApiPredictResponse.class);
                if (response != null && response.getNivelRiesgo() != null) {
                    logger.info("Inferencia FastAPI exitosa: nivel={}, score={}",
                            response.getNivelRiesgo(), response.getScoreRiesgo());
                    return response;
                }
            } else {
                logger.warn("FastAPI respondió con status {}: {}", httpResponse.statusCode(), httpResponse.body());
            }
        } catch (Exception ex) {
            logger.error("Error al conectar con microservicio FastAPI ({}). Usando evaluación de contingencia.", ex.getMessage());
        }

        return evaluacionBasalSeguridad(request, paciente);
    }

    private FastApiPredictResponse evaluacionBasalSeguridad(FastApiPredictRequest req, Paciente p) {
        int pulso = req.getPulsoPpm() != null ? req.getPulsoPpm() : 75;
        int pulsoMin = p != null && p.getFrecuenciaMin() != null ? p.getFrecuenciaMin() : 60;
        int pulsoMax = p != null && p.getFrecuenciaMax() != null ? p.getFrecuenciaMax() : 100;

        String nivelRiesgo = "NORMAL";
        double scoreRiesgo = 0.10;

        if (pulso >= 140 || pulso <= 40) {
            nivelRiesgo = "CRITICO";
            scoreRiesgo = 0.90;
        } else if (pulso > pulsoMax || pulso < pulsoMin) {
            nivelRiesgo = "MODERADO";
            scoreRiesgo = 0.65;
        }

        Map<String, Object> shapExplanation = new HashMap<>();
        shapExplanation.put("ppm", (pulso > pulsoMax || pulso < pulsoMin) ? 0.35 : 0.05);
        shapExplanation.put("imc", 0.05);
        shapExplanation.put("diabetes", 0.05);

        String shapJson = "{}";
        try {
            shapJson = objectMapper.writeValueAsString(shapExplanation);
        } catch (Exception ignored) {}

        return FastApiPredictResponse.builder()
                .nivelRiesgo(nivelRiesgo)
                .scoreRiesgo(scoreRiesgo)
                .explicacionShap(shapJson)
                .esRuido(false)
                .build();
    }
}
