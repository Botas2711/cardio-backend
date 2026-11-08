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
        if (usuarioRepository.count() > 0) {
            logger.info("Base de datos ya cuenta con usuarios inicializados. Omitiendo DataSeeder para resguardar la persistencia clínica.");
            return;
        }

        logger.info("Iniciando inicialización inicial de base de datos...");

        // 1. Limpieza total de tablas y ajuste de esquema
        try {
            jdbcTemplate.execute("ALTER TABLE paciente DROP COLUMN IF EXISTS uso_medicacion");
            jdbcTemplate.execute("ALTER TABLE paciente DROP COLUMN IF EXISTS tiroides");
            jdbcTemplate.execute("TRUNCATE TABLE evento_proceso, alerta_clinica, telemetria_senales, contacto_auxilio, paciente, usuario RESTART IDENTITY CASCADE");
            logger.info("Base de datos inicializada limpiamente. Cero telemetrías y cero alertas previas.");
        } catch (Exception ex) {
            logger.warn("Aviso durante la preparación inicial de tablas: {}", ex.getMessage());
        }

        // 2. Crear Cardiólogo Único: agustinalex14@gmail.com / Admin123
        Usuario cardiologo = Usuario.builder()
                .correo("agustinalex14@gmail.com")
                .claveHash(passwordEncoder.encode("Admin123"))
                .rol(Rol.CARDIOLOGO)
                .activo(true)
                .fechaCreacion(OffsetDateTime.now())
                .build();
        usuarioRepository.save(cardiologo);
        logger.info("Cardiólogo registrado: {} (clave: Admin123)", cardiologo.getCorreo());

        // 3. Crear Paciente 1: Botas Aguilar (botas2711@gmail.com / Botas2311@)
        Usuario userBotas = Usuario.builder()
                .correo("botas2711@gmail.com")
                .claveHash(passwordEncoder.encode("Botas2311@"))
                .rol(Rol.PACIENTE)
                .activo(true)
                .fechaCreacion(OffsetDateTime.now())
                .build();
        userBotas = usuarioRepository.save(userBotas);

        // Alias sin arroba por si se ingresa exactamente como el usuario lo redactó
        try {
            usuarioRepository.save(Usuario.builder()
                    .correo("botas2711gmail.com")
                    .claveHash(passwordEncoder.encode("Botas2311@"))
                    .rol(Rol.PACIENTE)
                    .activo(true)
                    .fechaCreacion(OffsetDateTime.now())
                    .build());
        } catch (Exception ignored) {}

        Paciente pacBotas = Paciente.builder()
                .usuario(userBotas)
                .dni("72849102")
                .nombres("Botas")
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
        pacBotas = pacienteRepository.save(pacBotas);

        ContactoAuxilio contactoBotas = ContactoAuxilio.builder()
                .paciente(pacBotas)
                .nombreCompleto("Familiar Botas Aguilar")
                .telefono("+51920628427")
                .relacion("Familiar de Emergencia")
                .build();
        contactoRepository.save(contactoBotas);
        logger.info("Paciente 1 registrado: Botas Aguilar (DNI: 72849102, Correo: botas2711@gmail.com / Clave: Botas2311@, Contacto: +51920628427)");

        // 4. Crear Paciente 2: Carlos Mendoza Herrera (carlos.mendoza@gmail.com / Botas2311@)
        Usuario userCarlos = Usuario.builder()
                .correo("carlos.mendoza@gmail.com")
                .claveHash(passwordEncoder.encode("Botas2311@"))
                .rol(Rol.PACIENTE)
                .activo(true)
                .fechaCreacion(OffsetDateTime.now())
                .build();
        userCarlos = usuarioRepository.save(userCarlos);

        Paciente pacCarlos = Paciente.builder()
                .usuario(userCarlos)
                .dni("32114890")
                .nombres("Carlos")
                .apellidos("Mendoza Herrera")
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
        pacCarlos = pacienteRepository.save(pacCarlos);

        ContactoAuxilio contactoCarlos = ContactoAuxilio.builder()
                .paciente(pacCarlos)
                .nombreCompleto("Familiar Carlos Mendoza")
                .telefono("+51920628427")
                .relacion("Hermano")
                .build();
        contactoRepository.save(contactoCarlos);
        logger.info("Paciente 2 registrado: Carlos Mendoza Herrera (DNI: 32114890, Correo: carlos.mendoza@gmail.com / Clave: Botas2311@)");

        logger.info("Inicialización de datos completada: 1 Cardiólogo, 2 Pacientes reales, 0 simulaciones.");
    }
}
