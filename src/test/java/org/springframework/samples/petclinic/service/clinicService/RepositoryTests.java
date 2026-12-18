package org.springframework.samples.petclinic.service.clinicService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.samples.petclinic.model.*;
import org.springframework.samples.petclinic.service.ClinicService;
import org.springframework.samples.petclinic.service.UserService;
import org.springframework.test.context.ActiveProfiles;

/**
 * Proves d'integració del servei i els repositoris amb base de dades en memòria.
 * Els mateixos tests s'executen amb JDBC, JPA i Spring Data JPA.
 * Cada test crea les seves dades i les esborra.
 */
abstract class RepositoryTests {

    @Autowired ClinicService clinic;
    @Autowired UserService users;

    Owner newOwner(String lastName) {
        Owner owner = new Owner();
        owner.setFirstName("Test");
        owner.setLastName(lastName);
        owner.setAddress("Carrer Major 1");
        owner.setCity("Vic");
        owner.setTelephone("6000000000");
        clinic.saveOwner(owner);
        return owner;
    }

    PetType newType(String name) {
        PetType type = new PetType();
        type.setName(name);
        clinic.savePetType(type);
        return type;
    }

    Pet newPet(Owner owner, PetType type) {
        Pet pet = new Pet();
        pet.setName("Mix");
        pet.setBirthDate(LocalDate.of(2020, 1, 1));
        pet.setType(type);
        owner.addPet(pet);
        clinic.savePet(pet);
        return pet;
    }

    Visit newVisit(int petId) {
        Visit visit = new Visit();
        visit.setPet(clinic.findPetById(petId));
        visit.setDescription("vacuna");
        clinic.saveVisit(visit);
        return visit;
    }

    @Test
    @DisplayName("Cicle complet d'Owner, Pet i Visit: crear, llegir, modificar i esborrar")
    void ownerPetVisitLifecycle() {
        Owner owner = newOwner("Zzcobertura");
        PetType type = newType("furó");
        Pet pet = newPet(owner, type);
        Visit visit = newVisit(pet.getId());

        assertThat(clinic.findOwnerById(owner.getId()).getPets()).extracting(Pet::getName).containsExactly("Mix");
        assertThat(clinic.findOwnerByLastName("Zzcob")).extracting(Owner::getId).contains(owner.getId());
        assertThat(clinic.findAllOwners()).extracting(Owner::getId).contains(owner.getId());
        assertThat(clinic.findAllPets()).extracting(Pet::getId).contains(pet.getId());
        assertThat(clinic.findPetTypes()).extracting(PetType::getName).contains("furó");
        assertThat(clinic.findVisitById(visit.getId()).getDescription()).isEqualTo("vacuna");
        assertThat(clinic.findVisitsByPetId(pet.getId())).extracting(Visit::getId).containsExactly(visit.getId());
        assertThat(clinic.findAllVisits()).extracting(Visit::getId).contains(visit.getId());

        Owner storedOwner = clinic.findOwnerById(owner.getId());
        storedOwner.setCity("Manlleu");
        clinic.saveOwner(storedOwner);
        assertThat(clinic.findOwnerById(owner.getId()).getCity()).isEqualTo("Manlleu");

        Pet storedPet = clinic.findPetById(pet.getId());
        storedPet.setName("Nou");
        clinic.savePet(storedPet);
        assertThat(clinic.findPetById(pet.getId()).getName()).isEqualTo("Nou");

        Visit storedVisit = clinic.findVisitById(visit.getId());
        storedVisit.setDescription("revisió");
        clinic.saveVisit(storedVisit);
        assertThat(clinic.findVisitById(visit.getId()).getDescription()).isEqualTo("revisió");

        clinic.deleteVisit(clinic.findVisitById(visit.getId()));
        assertThat(clinic.findVisitById(visit.getId())).isNull();

        clinic.deletePet(clinic.findPetById(pet.getId()));
        assertThat(clinic.findAllPets()).extracting(Pet::getId).doesNotContain(pet.getId());

        clinic.deleteOwner(clinic.findOwnerById(owner.getId()));
        assertThat(clinic.findOwnerById(owner.getId())).isNull();

        clinic.deletePetType(clinic.findPetTypeById(type.getId()));
        assertThat(clinic.findPetTypeById(type.getId())).isNull();
    }

    @Test
    @DisplayName("Tipus de mascota i especialitats: alta, modificació i baixa")
    void catalogLifecycle() {
        PetType type = newType("iguana");
        type.setName("iguana verda");
        clinic.savePetType(type);
        assertThat(clinic.findPetTypeById(type.getId()).getName()).isEqualTo("iguana verda");
        assertThat(clinic.findAllPetTypes()).extracting(PetType::getId).contains(type.getId());
        clinic.deletePetType(clinic.findPetTypeById(type.getId()));
        assertThat(clinic.findPetTypeById(type.getId())).isNull();

        Specialty specialty = new Specialty();
        specialty.setName("cardiologia");
        clinic.saveSpecialty(specialty);
        specialty.setName("oncologia");
        clinic.saveSpecialty(specialty);
        assertThat(clinic.findSpecialtyById(specialty.getId()).getName()).isEqualTo("oncologia");
        assertThat(clinic.findAllSpecialties()).extracting(Specialty::getId).contains(specialty.getId());
        assertThat(clinic.findSpecialtiesByNameIn(Set.of("oncologia")))
            .extracting(Specialty::getId).containsExactly(specialty.getId());
        clinic.deleteSpecialty(clinic.findSpecialtyById(specialty.getId()));
        assertThat(clinic.findSpecialtyById(specialty.getId())).isNull();
    }

    @Test
    @DisplayName("Veterinari amb especialitat: alta, modificació i baixa")
    void vetLifecycle() {
        Specialty specialty = clinic.findAllSpecialties().iterator().next();
        Vet vet = new Vet();
        vet.setFirstName("Joan");
        vet.setLastName("Serra");
        vet.addSpecialty(specialty);
        clinic.saveVet(vet);

        assertThat(clinic.findVetById(vet.getId()).getNrOfSpecialties()).isEqualTo(1);
        assertThat(clinic.findAllVets()).extracting(Vet::getId).contains(vet.getId());
        assertThat(clinic.findVets()).extracting(Vet::getId).contains(vet.getId());

        Vet stored = clinic.findVetById(vet.getId());
        stored.setLastName("Puig");
        clinic.saveVet(stored);
        assertThat(clinic.findVetById(vet.getId()).getLastName()).isEqualTo("Puig");

        clinic.deleteVet(clinic.findVetById(vet.getId()));
        assertThat(clinic.findVetById(vet.getId())).isNull();
    }

    @Test
    @DisplayName("Buscar un identificador inexistent retorna null")
    void missingEntities() {
        assertThat(clinic.findOwnerById(999999)).isNull();
        assertThat(clinic.findPetById(999999)).isNull();
        assertThat(clinic.findVisitById(999999)).isNull();
        assertThat(clinic.findVetById(999999)).isNull();
        assertThat(clinic.findPetTypeById(999999)).isNull();
        assertThat(clinic.findSpecialtyById(999999)).isNull();
    }

    @Test
    @DisplayName("Un usuari necessita un rol, i el prefix ROLE_ s'afegeix automàticament")
    void userRules() {
        User withoutRoles = new User();
        withoutRoles.setUsername("senserol");
        assertThatThrownBy(() -> users.saveUser(withoutRoles)).isInstanceOf(IllegalArgumentException.class);

        String name = "u" + getClass().getSimpleName().length() + "cov";
        for (String roleName : new String[] {"TESTER", "ROLE_AUDITOR"}) {
            User user = new User();
            user.setUsername(name);
            user.setPassword("{noop}prova");
            user.setEnabled(true);
            user.addRole(roleName);
            users.saveUser(user);
            assertThat(user.getRoles()).allSatisfy(role -> {
                assertThat(role.getName()).startsWith("ROLE_").doesNotStartWith("ROLE_ROLE_");
                assertThat(role.getUser()).isSameAs(user);
            });
        }
    }
}

@SpringBootTest
@ActiveProfiles({"jdbc", "hsqldb"})
class RepositoryJdbcTests extends RepositoryTests {

    @Test
    @DisplayName("JDBC: esborrar un tipus, una mascota o un propietari esborra les dades que en depenen")
    void cascadeDeletes() {
        Owner owner = newOwner("Zzcascada");

        PetType type = newType("eriçó");
        Pet first = newPet(owner, type);
        int firstVisit = newVisit(first.getId()).getId();
        clinic.deletePetType(clinic.findPetTypeById(type.getId()));
        assertThat(clinic.findVisitById(firstVisit)).isNull();
        assertThat(clinic.findOwnerById(owner.getId()).getPets()).isEmpty();

        PetType other = newType("conill");
        Pet second = newPet(clinic.findOwnerById(owner.getId()), other);
        int secondVisit = newVisit(second.getId()).getId();
        clinic.deletePet(clinic.findPetById(second.getId()));
        assertThat(clinic.findVisitById(secondVisit)).isNull();

        Pet third = newPet(clinic.findOwnerById(owner.getId()), other);
        int thirdVisit = newVisit(third.getId()).getId();
        clinic.deleteOwner(clinic.findOwnerById(owner.getId()));
        assertThat(clinic.findVisitById(thirdVisit)).isNull();
        clinic.deletePetType(clinic.findPetTypeById(other.getId()));
    }
}

@SpringBootTest
@ActiveProfiles({"jpa", "hsqldb"})
class RepositoryJpaTests extends RepositoryTests {
}

@SpringBootTest
@ActiveProfiles({"spring-data-jpa", "hsqldb"})
class RepositorySpringDataTests extends RepositoryTests {
}
