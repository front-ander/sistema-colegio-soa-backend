package com.developerander.auth.controller;

import com.developerander.auth.dto.RegistroApoderadoRequest;
import com.developerander.auth.dto.RegistroEstudianteRequest;
import com.developerander.auth.entity.RolUsuario;
import com.developerander.auth.entity.UsuarioEntity;
import com.developerander.auth.repository.UsuarioRepository;
import com.developerander.auth.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private static final String DNI = "00000000";
    private static final String ID_ESTUDIANTE = "estudiante-123";

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private final RestTemplate restTemplate = new RestTemplate();
    private AuthController controller;
    private MockRestServiceServer mockServer;

    @BeforeEach
    void setUp() {
        controller = new AuthController();
        ReflectionTestUtils.setField(controller, "usuarioRepository", usuarioRepository);
        ReflectionTestUtils.setField(controller, "passwordEncoder", passwordEncoder);
        ReflectionTestUtils.setField(controller, "jwtService", jwtService);
        ReflectionTestUtils.setField(controller, "alumnosUrl", "http://localhost:8082");
        ReflectionTestUtils.setField(controller, "restTemplate", restTemplate);
        mockServer = MockRestServiceServer.createServer(restTemplate);
    }

    @Test
    void registrationReusesAutoProvisionedAccountAndSetsChosenPassword() {
        UsuarioEntity provisioned = new UsuarioEntity();
        provisioned.setIdUsuario("usuario-aprovisionado");
        provisioned.setUsername(DNI);
        provisioned.setPassword("hash-temporal");
        provisioned.setRol(RolUsuario.ESTUDIANTE);
        provisioned.setIdEstudiante(ID_ESTUDIANTE);
        provisioned.setActivo(true);

        when(usuarioRepository.findByUsername(DNI)).thenReturn(Optional.empty(), Optional.of(provisioned));
        when(passwordEncoder.encode("ClaveSegura123")).thenReturn("hash-elegido");
        when(jwtService.generarToken(any(UsuarioEntity.class))).thenReturn("token-temporal", "token-final");

        mockServer.expect(requestTo("http://localhost:8082/api/v1/estudiantes/dni/" + DNI))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        mockServer.expect(requestTo("http://localhost:8082/api/v1/estudiantes"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.content().json(
                        "{\"dni\":\"00000000\",\"nombres\":\"Estudiante\",\"apellidos\":\"Prueba\","
                                + "\"fechaNacimiento\":\"2010-01-01\",\"sexo\":\"M\","
                                + "\"direccion\":\"Dirección de prueba\",\"parentesco\":\"Padre\","
                                + "\"apoderado\":{\"dni\":\"11111111\",\"nombres\":\"Tutor\","
                                + "\"apellidos\":\"Prueba\",\"celular\":\"000000000\","
                                + "\"correo\":\"apoderado@example.invalid\"}}"))
                .andRespond(withSuccess("{\"idEstudiante\":\"" + ID_ESTUDIANTE + "\"}", MediaType.APPLICATION_JSON));

        RegistroEstudianteRequest request = new RegistroEstudianteRequest();
        request.setUsername(DNI);
        request.setPassword("ClaveSegura123");
        request.setDni(DNI);
        request.setNombres("Estudiante");
        request.setApellidos("Prueba");
        request.setFechaNacimiento("2010-01-01");
        request.setSexo("M");
        request.setDireccion("Dirección de prueba");
        request.setParentesco("Padre");

        RegistroApoderadoRequest apoderado = new RegistroApoderadoRequest();
        apoderado.setDni("11111111");
        apoderado.setNombres("Tutor");
        apoderado.setApellidos("Prueba");
        apoderado.setCelular("000000000");
        apoderado.setCorreo("apoderado@example.invalid");
        request.setApoderado(apoderado);

        var response = controller.registrarEstudiante(request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals("hash-elegido", provisioned.getPassword());
        assertEquals(ID_ESTUDIANTE, provisioned.getIdEstudiante());
        verify(usuarioRepository).save(provisioned);
        mockServer.verify();
    }
}
