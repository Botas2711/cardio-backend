package pe.edu.upc.cardio.api.config;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.upc.cardio.api.model.*;
import pe.edu.upc.cardio.api.repository.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(DataSeeder.class);

    private final UsuarioRepository usuarioRepository;
    private final PacienteRepository pacienteRepository;
    private final ContactoAuxilioRepository contactoRepository;
    private final PasswordEncoder passwordEncoder;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void run(String... args) {
        boolean yaInicializado = pacienteRepository.findByDni("32114890")
                .map(p -> "Larico".equalsIgnoreCase(p.getApellidos()))
                .orElse(false);

        if (yaInicializado) {
            logger.info("Base de datos ya cuenta con Elvis Larico y las tablas purgadas. Omitiendo DataSeeder.");
            return;
        }

        logger.info("Iniciando purga y reconfiguración con los nuevos usuarios oficiales...");

        // 1. Limpieza total de tablas en Supabase
        try {
            jdbcTemplate.execute("ALTER TABLE paciente DROP COLUMN IF EXISTS uso_medicacion");
            jdbcTemplate.execute("ALTER TABLE paciente DROP COLUMN IF EXISTS tiroides");
            jdbcTemplate.execute("TRUNCATE TABLE evento_proceso, alerta_clinica, telemetria_senales, contacto_auxilio, paciente, usuario RESTART IDENTITY CASCADE");
            logger.info("Base de datos en Supabase purgada exitosamente. Cero telemetrías y cero alertas antiguas.");
        } catch (Exception ex) {
            logger.warn("Aviso durante la limpieza de tablas: {}", ex.getMessage());
        }

        // 2. Crear Cardiólogo Único: medico11@gmail.com / Admin123
        Usuario cardiologo = Usuario.builder()
                .correo("medico11@gmail.com")
                .claveHash(passwordEncoder.encode("Admin123"))
                .rol(Rol.CARDIOLOGO)
                .activo(true)
                .fechaCreacion(OffsetDateTime.now())
                .build();
        usuarioRepository.save(cardiologo);
        logger.info("Cardiólogo registrado: {} (clave: Admin123)", cardiologo.getCorreo());

        // 3. Crear Paciente 1: agustin@gmail.com / Agustin123
        Usuario userAgustin = Usuario.builder()
                .correo("agustin@gmail.com")
                .claveHash(passwordEncoder.encode("Agustin123"))
                .rol(Rol.PACIENTE)
                .activo(true)
                .fechaCreacion(OffsetDateTime.now())
                .build();
        userAgustin = usuarioRepository.save(userAgustin);

        Paciente pacAgustin = Paciente.builder()
                .usuario(userAgustin)
                .dni("72849102")
                .nombres("Agustin")
                .apellidos("Aguilar")
                .fechaNacimiento(LocalDate.of(1982, 11, 27))
                .genero("MASCULINO")
                .edad(44)
                .pesoKg(new BigDecimal("78.0"))
                .tallaCm(172)
                .imc(new BigDecimal("26.4"))
                .obesidad(false)
                .tabaquismo(false)
                .consumoAlcohol(false)
                .diabetes(false)
                .antecedentesCv(false)
                .hipertension(false)
                .acv(false)
                .frecuenciaMin(60)
                .frecuenciaMax(100)
                .build();
        pacAgustin = pacienteRepository.save(pacAgustin);

        ContactoAuxilio contactoAgustin = ContactoAuxilio.builder()
                .paciente(pacAgustin)
                .nombreCompleto("Familiar Agustin Aguilar")
                .telefono("+51920628427")
                .relacion("Familiar de Emergencia")
                .build();
        contactoRepository.save(contactoAgustin);
        logger.info("Paciente 1 registrado: Agustin Aguilar (DNI: 72849102, Correo: agustin@gmail.com / Clave: Agustin123, Contacto: +51920628427)");

        // 4. Crear Paciente 2: elvis@gmail.com / Elvis123
        Usuario userElvis = Usuario.builder()
                .correo("elvis@gmail.com")
                .claveHash(passwordEncoder.encode("Elvis123"))
                .rol(Rol.PACIENTE)
                .activo(true)
                .fechaCreacion(OffsetDateTime.now())
                .build();
        userElvis = usuarioRepository.save(userElvis);

        Paciente pacElvis = Paciente.builder()
                .usuario(userElvis)
                .dni("32114890")
                .nombres("Elvis")
                .apellidos("Larico")
                .fechaNacimiento(LocalDate.of(1973, 5, 14))
                .genero("MASCULINO")
                .edad(53)
                .pesoKg(new BigDecimal("88.0"))
                .tallaCm(168)
                .imc(new BigDecimal("31.2"))
                .obesidad(true)
                .tabaquismo(true)
                .consumoAlcohol(false)
                .diabetes(true)
                .antecedentesCv(true)
                .hipertension(true)
                .acv(false)
                .frecuenciaMin(60)
                .frecuenciaMax(100)
                .build();
        pacElvis = pacienteRepository.save(pacElvis);

        ContactoAuxilio contactoElvis = ContactoAuxilio.builder()
                .paciente(pacElvis)
                .nombreCompleto("Familiar Elvis Larico")
                .telefono("+51920628427")
                .relacion("Hermano")
                .build();
        contactoRepository.save(contactoElvis);
        logger.info("Paciente 2 registrado: Elvis Larico (DNI: 32114890, Correo: elvis@gmail.com / Clave: Elvis123)");

        logger.info("Inicialización de nuevos usuarios completada: 1 Cardiólogo (medico11), 2 Pacientes (agustin, elvis).");
    }
}
