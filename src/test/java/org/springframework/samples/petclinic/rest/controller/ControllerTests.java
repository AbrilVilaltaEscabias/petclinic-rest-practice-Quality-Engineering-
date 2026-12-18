package org.springframework.samples.petclinic.rest.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.orm.ObjectRetrievalFailureException;
import org.springframework.samples.petclinic.mapper.*;
import org.springframework.samples.petclinic.model.*;
import org.springframework.samples.petclinic.rest.advice.ExceptionControllerAdvice;
import org.springframework.samples.petclinic.rest.dto.*;
import org.springframework.samples.petclinic.service.ClinicService;
import org.springframework.samples.petclinic.service.UserService;
import org.springframework.samples.petclinic.util.CallMonitoringAspect;
import org.springframework.samples.petclinic.util.EntityUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;

/**
 * Proves unitàries dels controladors REST: els serveis són simulacres de Mockito,
 * així que no hi intervé cap base de dades.
 */
@SpringJUnitConfig(classes = {
    OwnerMapperImpl.class, PetMapperImpl.class, PetTypeMapperImpl.class, SpecialtyMapperImpl.class,
    UserMapperImpl.class, VisitMapperImpl.class
})
class ControllerTests {

    @Autowired OwnerMapper ownerMapper;
    @Autowired PetMapper petMapper;
    @Autowired PetTypeMapper petTypeMapper;
    @Autowired SpecialtyMapper specialtyMapper;
    @Autowired UserMapper userMapper;
    @Autowired VisitMapper visitMapper;

    @MockitoBean ClinicService clinic;
    @MockitoBean UserService users;

    OwnerRestController owners;
    PetRestController pets;
    PetTypeRestController petTypes;
    SpecialtyRestController specialties;
    VisitRestController visits;
    MockMvc mvc;

    Owner owner;
    Pet pet;
    PetType type;
    Visit visit;

    @BeforeEach
    void setUp() {
        owners = new OwnerRestController(clinic, ownerMapper, petMapper, visitMapper);
        pets = new PetRestController(clinic, petMapper);
        petTypes = new PetTypeRestController(clinic, petTypeMapper);
        specialties = new SpecialtyRestController(clinic, specialtyMapper);
        visits = new VisitRestController(clinic, visitMapper);
        mvc = MockMvcBuilders.standaloneSetup(owners, petTypes)
            .setControllerAdvice(new ExceptionControllerAdvice()).build();

        type = new PetType();
        type.setId(3);
        type.setName("cat");
        owner = new Owner();
        owner.setId(1);
        owner.setFirstName("Anna");
        owner.setLastName("Puig");
        pet = new Pet();
        pet.setId(2);
        pet.setName("Mix");
        pet.setType(type);
        owner.addPet(pet);
        visit = new Visit();
        visit.setId(4);
        visit.setDescription("vacuna");
        pet.addVisit(visit);
    }

    private OwnerFieldsDto ownerFields() {
        OwnerFieldsDto dto = new OwnerFieldsDto();
        dto.setFirstName("Joan");
        dto.setLastName("Serra");
        dto.setAddress("Carrer Nou 2");
        dto.setCity("Vic");
        dto.setTelephone("6000000000");
        return dto;
    }

    private PetFieldsDto petFields() {
        PetFieldsDto dto = new PetFieldsDto();
        dto.setName("Nou");
        dto.setBirthDate(LocalDate.of(2021, 1, 1));
        dto.setType(petTypeMapper.toPetTypeDto(type));
        return dto;
    }

    @Test
    @DisplayName("Owners: llistar i consultar retorna 200 o 404")
    void readOwners() {
        assertThat(owners.listOwners(null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        when(clinic.findAllOwners()).thenReturn(List.of(owner));
        when(clinic.findOwnerByLastName("Puig")).thenReturn(List.of(owner));
        assertThat(owners.listOwners(null).getBody()).hasSize(1);
        assertThat(owners.listOwners("Puig").getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(owners.getOwner(99).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        when(clinic.findOwnerById(1)).thenReturn(owner);
        assertThat(owners.getOwner(1).getBody().getLastName()).isEqualTo("Puig");
    }

    @Test
    @DisplayName("Owners: crear, modificar i esborrar")
    void writeOwners() {
        doAnswer(call -> {
            ((Owner) call.getArgument(0)).setId(7);
            return null;
        }).when(clinic).saveOwner(any());
        var created = owners.addOwner(ownerFields());
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getHeaders().getLocation()).hasToString("/api/owners/7");

        assertThat(owners.updateOwner(99, ownerFields()).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(owners.deleteOwner(99).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(clinic, never()).deleteOwner(any());

        when(clinic.findOwnerById(1)).thenReturn(owner);
        assertThat(owners.updateOwner(1, ownerFields()).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(owner.getFirstName()).isEqualTo("Joan");
        assertThat(owner.getAddress()).isEqualTo("Carrer Nou 2");
        assertThat(owners.deleteOwner(1).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(clinic).deleteOwner(owner);
    }

    @Test
    @DisplayName("Mascotes i visites d'un propietari")
    void ownerPets() {
        assertThat(owners.getOwnersPet(1, 2).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(owners.updateOwnersPet(1, 2, petFields()).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        when(clinic.findOwnerById(1)).thenReturn(owner);
        assertThat(owners.getOwnersPet(1, 2).getBody().getName()).isEqualTo("Mix");
        assertThat(owners.getOwnersPet(1, 99).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(owners.updateOwnersPet(1, 2, petFields()).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        when(clinic.findPetById(2)).thenReturn(pet);
        assertThat(owners.updateOwnersPet(1, 2, petFields()).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(pet.getName()).isEqualTo("Nou");

        assertThat(owners.addPetToOwner(1, petFields()).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        VisitFieldsDto fields = new VisitFieldsDto();
        fields.setDescription("revisió");
        assertThat(owners.addVisitToOwner(1, 2, fields).getBody().getPetId()).isEqualTo(2);
    }

    @Test
    @DisplayName("Pets: llistar, consultar, modificar i esborrar")
    void petEndpoints() {
        assertThat(pets.listPets().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(pets.getPet(2).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        PetDto dto = petMapper.toPetDto(pet);
        assertThat(pets.updatePet(2, dto).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(pets.deletePet(2).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        when(clinic.findAllPets()).thenReturn(List.of(pet));
        when(clinic.findPetById(2)).thenReturn(pet);
        assertThat(pets.listPets().getBody()).hasSize(1);
        assertThat(pets.getPet(2).getStatusCode()).isEqualTo(HttpStatus.OK);
        dto.setName("Nou");
        assertThat(pets.updatePet(2, dto).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(pet.getName()).isEqualTo("Nou");
        assertThat(pets.deletePet(2).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(clinic).deletePet(pet);
    }

    @Test
    @DisplayName("PetTypes: CRUD i respostes 404")
    void petTypeEndpoints() {
        PetTypeDto dto = petTypeMapper.toPetTypeDto(type);
        assertThat(petTypes.listPetTypes().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(petTypes.getPetType(3).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(petTypes.updatePetType(3, dto).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(petTypes.deletePetType(3).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        when(clinic.findAllPetTypes()).thenReturn(List.of(type));
        when(clinic.findPetTypeById(3)).thenReturn(type);
        assertThat(petTypes.listPetTypes().getBody()).hasSize(1);
        assertThat(petTypes.getPetType(3).getBody().getName()).isEqualTo("cat");
        PetTypeFieldsDto fields = new PetTypeFieldsDto();
        fields.setName("dog");
        assertThat(petTypes.addPetType(fields).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        dto.setName("dog");
        assertThat(petTypes.updatePetType(3, dto).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(type.getName()).isEqualTo("dog");
        assertThat(petTypes.deletePetType(3).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(clinic).deletePetType(type);
    }

    @Test
    @DisplayName("Specialties: CRUD i respostes 404")
    void specialtyEndpoints() {
        Specialty specialty = new Specialty();
        specialty.setId(5);
        specialty.setName("surgery");
        SpecialtyDto dto = specialtyMapper.toSpecialtyDto(specialty);
        assertThat(specialties.listSpecialties().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(specialties.getSpecialty(5).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(specialties.updateSpecialty(5, dto).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(specialties.deleteSpecialty(5).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        when(clinic.findAllSpecialties()).thenReturn(List.of(specialty));
        when(clinic.findSpecialtyById(5)).thenReturn(specialty);
        assertThat(specialties.listSpecialties().getBody()).hasSize(1);
        assertThat(specialties.getSpecialty(5).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(specialties.addSpecialty(dto).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        dto.setName("radiology");
        assertThat(specialties.updateSpecialty(5, dto).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(specialty.getName()).isEqualTo("radiology");
        assertThat(specialties.deleteSpecialty(5).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(clinic).deleteSpecialty(specialty);
    }

    @Test
    @DisplayName("Visits: CRUD i respostes 404")
    void visitEndpoints() {
        VisitDto dto = visitMapper.toVisitDto(visit);
        VisitFieldsDto fields = new VisitFieldsDto();
        fields.setDescription("revisió");
        assertThat(visits.listVisits().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(visits.getVisit(4).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(visits.updateVisit(4, fields).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(visits.deleteVisit(4).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        when(clinic.findAllVisits()).thenReturn(List.of(visit));
        when(clinic.findVisitById(4)).thenReturn(visit);
        assertThat(visits.listVisits().getBody()).hasSize(1);
        assertThat(visits.getVisit(4).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(visits.addVisit(dto).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(visits.updateVisit(4, fields).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(visit.getDescription()).isEqualTo("revisió");
        assertThat(visits.deleteVisit(4).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(clinic).deleteVisit(visit);
    }

    @Test
    @DisplayName("Usuaris i redirecció de l'arrel a Swagger")
    void userAndRoot() throws Exception {
        UserDto dto = new UserDto();
        dto.setUsername("anna");
        var response = new UserRestController(users, userMapper).addUser(dto);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        verify(users).saveUser(any());

        RootRestController root = new RootRestController();
        ReflectionTestUtils.setField(root, "servletContextPath", "/petclinic");
        MockHttpServletResponse http = new MockHttpServletResponse();
        root.redirectToSwagger(http);
        assertThat(http.getRedirectedUrl()).isEqualTo("/petclinic/swagger-ui/index.html");
    }

    @Test
    @DisplayName("Capa HTTP: validació i gestió d'errors")
    void httpErrors() throws Exception {
        mvc.perform(post("/api/pettypes").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());
        when(clinic.findOwnerById(1)).thenThrow(new IllegalStateException("error"));
        mvc.perform(get("/api/owners/1")).andExpect(status().isInternalServerError());
        when(clinic.findOwnerById(2)).thenThrow(new DataIntegrityViolationException("error"));
        mvc.perform(get("/api/owners/2")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("BindingErrorsResponse detecta identificadors incoherents")
    void bindingErrors() {
        assertThat(new BindingErrorsResponse().toJSON()).isEqualTo("[]");
        assertThat(new BindingErrorsResponse(5).toJSON()).contains("must not be specified");
        assertThat(new BindingErrorsResponse(1, 2).toJSON()).contains("does not match pathId: 1");
        assertThat(new BindingErrorsResponse(1, 1).toJSON()).isEqualTo("[]");

        var result = new BeanPropertyBindingResult(owner, "owner");
        result.addError(new FieldError("owner", "city", "obligatori"));
        BindingErrorsResponse errors = new BindingErrorsResponse();
        errors.addAllErrors(result);
        assertThat(errors.toString()).contains("city", "obligatori");
    }

    @Test
    @DisplayName("EntityUtils troba per identificador o llança una excepció")
    void entityUtils() {
        assertThat(EntityUtils.getById(List.of(type), PetType.class, 3)).isSameAs(type);
        assertThatThrownBy(() -> EntityUtils.getById(List.of(type), PetType.class, 9))
            .isInstanceOf(ObjectRetrievalFailureException.class);
    }

    @Test
    @DisplayName("El monitor de crides només compta quan està activat")
    void callMonitoring() throws Throwable {
        CallMonitoringAspect aspect = new CallMonitoringAspect();
        ProceedingJoinPoint call = mock(ProceedingJoinPoint.class);
        when(call.toShortString()).thenReturn("prova");
        when(call.proceed()).thenReturn("ok");

        assertThat(aspect.getCallTime()).isZero();
        assertThat(aspect.invoke(call)).isEqualTo("ok");
        assertThat(aspect.getCallCount()).isEqualTo(1);
        assertThat(aspect.getCallTime()).isGreaterThanOrEqualTo(0);
        aspect.reset();
        aspect.setEnabled(false);
        assertThat(aspect.isEnabled()).isFalse();
        aspect.invoke(call);
        assertThat(aspect.getCallCount()).isZero();
    }
}
