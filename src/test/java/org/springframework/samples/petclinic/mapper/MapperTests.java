package org.springframework.samples.petclinic.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.samples.petclinic.model.*;
import org.springframework.samples.petclinic.rest.dto.*;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * Proves unitàries dels mappers: només es carreguen les classes generades per MapStruct,
 * sense base de dades ni servidor web.
 */
@SpringJUnitConfig(classes = {
    OwnerMapperImpl.class, PetMapperImpl.class, PetTypeMapperImpl.class, SpecialtyMapperImpl.class,
    UserMapperImpl.class, VetMapperImpl.class, VisitMapperImpl.class
})
class MapperTests {

    @Autowired OwnerMapper ownerMapper;
    @Autowired PetMapper petMapper;
    @Autowired PetTypeMapper petTypeMapper;
    @Autowired SpecialtyMapper specialtyMapper;
    @Autowired UserMapper userMapper;
    @Autowired VetMapper vetMapper;
    @Autowired VisitMapper visitMapper;

    private static final LocalDate DATE = LocalDate.of(2020, 5, 17);

    private Owner sampleOwner() {
        PetType type = new PetType();
        type.setId(3);
        type.setName("cat");

        Owner owner = new Owner();
        owner.setId(1);
        owner.setFirstName("Anna");
        owner.setLastName("Puig");
        owner.setAddress("Carrer Major 1");
        owner.setCity("Vic");
        owner.setTelephone("6000000000");

        Pet pet = new Pet();
        pet.setId(2);
        pet.setName("Mix");
        pet.setBirthDate(DATE);
        pet.setType(type);
        owner.addPet(pet);

        Visit visit = new Visit();
        visit.setId(4);
        visit.setDate(DATE);
        visit.setDescription("vacuna");
        pet.addVisit(visit);
        return owner;
    }

    @Test
    @DisplayName("Owner amb mascotes i visites es converteix a DTO sense perdre dades")
    void ownerToDtoAndBack() {
        OwnerDto dto = ownerMapper.toOwnerDto(sampleOwner());

        assertThat(dto.getId()).isEqualTo(1);
        assertThat(dto.getFirstName()).isEqualTo("Anna");
        assertThat(dto.getLastName()).isEqualTo("Puig");
        assertThat(dto.getAddress()).isEqualTo("Carrer Major 1");
        assertThat(dto.getCity()).isEqualTo("Vic");
        assertThat(dto.getTelephone()).isEqualTo("6000000000");
        assertThat(dto.getPets()).hasSize(1);
        PetDto pet = dto.getPets().get(0);
        assertThat(pet.getOwnerId()).isEqualTo(1);
        assertThat(pet.getType().getName()).isEqualTo("cat");
        assertThat(pet.getVisits()).extracting(VisitDto::getDescription).containsExactly("vacuna");

        Owner back = ownerMapper.toOwner(dto);
        assertThat(back.getId()).isEqualTo(1);
        assertThat(back.getPets()).extracting(Pet::getName).containsExactly("Mix");
    }

    @Test
    @DisplayName("En crear un Owner, l'identificador i les mascotes els decideix el servidor")
    void ownerFromFieldsIgnoresIdAndPets() {
        OwnerFieldsDto fields = new OwnerFieldsDto();
        fields.setFirstName("Anna");
        fields.setCity("Vic");

        Owner owner = ownerMapper.toOwner(fields);

        assertThat(owner.getId()).isNull();
        assertThat(owner.getFirstName()).isEqualTo("Anna");
        assertThat(owner.getCity()).isEqualTo("Vic");
        assertThat(owner.getPets()).isEmpty();
    }

    @Test
    @DisplayName("Les col·leccions d'Owner conserven tots els elements")
    void ownerCollections() {
        List<OwnerDto> dtos = ownerMapper.toOwnerDtoCollection(List.of(sampleOwner()));

        assertThat(dtos).extracting(OwnerDto::getLastName).containsExactly("Puig");
        assertThat(ownerMapper.toOwners(dtos)).extracting(Owner::getLastName).containsExactly("Puig");
    }

    @Test
    @DisplayName("Pet es converteix en els dos sentits i enllaça l'identificador del propietari")
    void petMappings() {
        Pet pet = sampleOwner().getPets().get(0);

        PetDto dto = petMapper.toPetDto(pet);
        assertThat(dto.getName()).isEqualTo("Mix");
        assertThat(dto.getBirthDate()).isEqualTo(DATE);
        assertThat(dto.getOwnerId()).isEqualTo(1);

        Pet back = petMapper.toPet(dto);
        assertThat(back.getOwner().getId()).isEqualTo(1);
        assertThat(back.getType().getId()).isEqualTo(3);
        assertThat(back.getVisits()).hasSize(1);

        assertThat(petMapper.toPetsDto(List.of(pet))).hasSize(1);
        assertThat(petMapper.toPets(List.of(dto))).hasSize(1);
        assertThat(petMapper.toPetTypeDtos(List.of(pet.getType())))
            .extracting(PetTypeDto::getName).containsExactly("cat");
        assertThat(petMapper.toPetType(petMapper.toPetTypeDto(pet.getType())).getName()).isEqualTo("cat");

        PetFieldsDto fields = new PetFieldsDto();
        fields.setName("Nou");
        fields.setBirthDate(DATE);
        fields.setType(dto.getType());
        Pet created = petMapper.toPet(fields);
        assertThat(created.getId()).isNull();
        assertThat(created.getOwner()).isNull();
        assertThat(created.getName()).isEqualTo("Nou");
    }

    @Test
    @DisplayName("PetType: conversions i creació sense identificador")
    void petTypeMappings() {
        PetType type = sampleOwner().getPets().get(0).getType();

        PetTypeDto dto = petTypeMapper.toPetTypeDto(type);
        assertThat(dto.getId()).isEqualTo(3);
        assertThat(petTypeMapper.toPetType(dto).getName()).isEqualTo("cat");
        assertThat(petTypeMapper.toPetTypeDtos(List.of(type))).hasSize(1);

        PetTypeFieldsDto fields = petTypeMapper.toPetTypeFieldsDto(type);
        assertThat(fields.getName()).isEqualTo("cat");
        assertThat(petTypeMapper.toPetType(fields).getId()).isNull();
    }

    @Test
    @DisplayName("Visit enllaça petId amb la mascota en els dos sentits")
    void visitMappings() {
        Visit visit = sampleOwner().getPets().get(0).getVisits().get(0);

        VisitDto dto = visitMapper.toVisitDto(visit);
        assertThat(dto.getPetId()).isEqualTo(2);
        assertThat(dto.getDate()).isEqualTo(DATE);
        assertThat(visitMapper.toVisit(dto).getPet().getId()).isEqualTo(2);
        assertThat(visitMapper.toVisitsDto(List.of(visit))).hasSize(1);

        VisitFieldsDto fields = new VisitFieldsDto();
        fields.setDescription("revisió");
        Visit created = visitMapper.toVisit(fields);
        assertThat(created.getId()).isNull();
        assertThat(created.getPet()).isNull();
        assertThat(created.getDescription()).isEqualTo("revisió");
    }

    @Test
    @DisplayName("Vet i les seves especialitats es converteixen correctament")
    void vetAndSpecialtyMappings() {
        Specialty specialty = new Specialty();
        specialty.setId(7);
        specialty.setName("surgery");
        Vet vet = new Vet();
        vet.setId(5);
        vet.setFirstName("Joan");
        vet.setLastName("Serra");
        vet.addSpecialty(specialty);

        VetDto dto = vetMapper.toVetDto(vet);
        assertThat(dto.getSpecialties()).extracting(SpecialtyDto::getName).containsExactly("surgery");
        assertThat(vetMapper.toVet(dto).getSpecialties()).hasSize(1);
        assertThat(vetMapper.toVetDtos(List.of(vet))).hasSize(1);

        VetFieldsDto fields = new VetFieldsDto();
        fields.setFirstName("Joan");
        fields.setSpecialties(dto.getSpecialties());
        Vet created = vetMapper.toVet(fields);
        assertThat(created.getId()).isNull();
        assertThat(created.getNrOfSpecialties()).isEqualTo(1);

        SpecialtyDto specialtyDto = specialtyMapper.toSpecialtyDto(specialty);
        assertThat(specialtyMapper.toSpecialty(specialtyDto).getId()).isEqualTo(7);
        assertThat(specialtyMapper.toSpecialtyDtos(List.of(specialty))).hasSize(1);
        assertThat(specialtyMapper.toSpecialtys(List.of(specialtyDto))).hasSize(1);
    }

    @Test
    @DisplayName("User i Role conserven nom, estat i rols")
    void userAndRoleMappings() {
        User user = new User();
        user.setUsername("admin");
        user.setEnabled(true);
        user.addRole("ADMIN");

        UserDto dto = userMapper.toUserDto(user);
        assertThat(dto.getUsername()).isEqualTo("admin");
        assertThat(dto.getEnabled()).isTrue();
        assertThat(dto.getRoles()).extracting(RoleDto::getName).containsExactly("ADMIN");
        assertThat(userMapper.toUser(dto).getRoles()).extracting(Role::getName).containsExactly("ADMIN");

        Role role = user.getRoles().iterator().next();
        RoleDto roleDto = userMapper.toRoleDto(role);
        assertThat(userMapper.toRole(roleDto).getUser()).isNull();
        assertThat(userMapper.toRoleDtos(List.of(role))).hasSize(1);
        assertThat(userMapper.toRoles(List.of(roleDto))).hasSize(1);
    }

    @Test
    @DisplayName("Una entrada nul·la retorna nul en lloc de llançar una excepció")
    void nullInputs() {
        assertThat(ownerMapper.toOwnerDto(null)).isNull();
        assertThat(ownerMapper.toOwner((OwnerDto) null)).isNull();
        assertThat(ownerMapper.toOwner((OwnerFieldsDto) null)).isNull();
        assertThat(ownerMapper.toOwnerDtoCollection(null)).isNull();
        assertThat(ownerMapper.toOwners(null)).isNull();

        assertThat(petMapper.toPetDto(null)).isNull();
        assertThat(petMapper.toPetsDto(null)).isNull();
        assertThat(petMapper.toPets(null)).isNull();
        assertThat(petMapper.toPet((PetDto) null)).isNull();
        assertThat(petMapper.toPet((PetFieldsDto) null)).isNull();
        assertThat(petMapper.toPetTypeDto(null)).isNull();
        assertThat(petMapper.toPetType(null)).isNull();
        assertThat(petMapper.toPetTypeDtos(null)).isNull();

        assertThat(petTypeMapper.toPetType((PetTypeDto) null)).isNull();
        assertThat(petTypeMapper.toPetType((PetTypeFieldsDto) null)).isNull();
        assertThat(petTypeMapper.toPetTypeDto(null)).isNull();
        assertThat(petTypeMapper.toPetTypeFieldsDto(null)).isNull();
        assertThat(petTypeMapper.toPetTypeDtos(null)).isNull();

        assertThat(specialtyMapper.toSpecialty(null)).isNull();
        assertThat(specialtyMapper.toSpecialtyDto(null)).isNull();
        assertThat(specialtyMapper.toSpecialtyDtos(null)).isNull();
        assertThat(specialtyMapper.toSpecialtys(null)).isNull();

        assertThat(userMapper.toRole(null)).isNull();
        assertThat(userMapper.toRoleDto(null)).isNull();
        assertThat(userMapper.toRoleDtos(null)).isNull();
        assertThat(userMapper.toUser(null)).isNull();
        assertThat(userMapper.toUserDto(null)).isNull();
        assertThat(userMapper.toRoles(null)).isNull();

        assertThat(vetMapper.toVet((VetDto) null)).isNull();
        assertThat(vetMapper.toVet((VetFieldsDto) null)).isNull();
        assertThat(vetMapper.toVetDto(null)).isNull();
        assertThat(vetMapper.toVetDtos(null)).isNull();

        assertThat(visitMapper.toVisit((VisitDto) null)).isNull();
        assertThat(visitMapper.toVisit((VisitFieldsDto) null)).isNull();
        assertThat(visitMapper.toVisitDto(null)).isNull();
        assertThat(visitMapper.toVisitsDto(null)).isNull();
    }
}
