package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import jakarta.persistence.Column;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserManagementEntityTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void initValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void validPassengerUserPassesValidationAndNormalizesEmail() {
        User user = User.createPublicRegistration(
                "Ananya Sharma",
                "Ananya.Sharma@Example.com",
                "+919845012345",
                "hashed_secret_value",
                UserRole.PASSENGER
        );

        Set<ConstraintViolation<User>> violations = validator.validate(user);

        assertTrue(violations.isEmpty());
        assertEquals("ananya.sharma@example.com", user.getEmail());
        assertEquals(UserRole.PASSENGER, user.getRole());
        assertEquals(UserStatus.PENDING, user.getStatus());
    }

    @Test
    void publicRegistrationRejectsAdminRole() {
        assertThrows(
                InvalidRequestException.class,
                () -> User.createPublicRegistration(
                        "System Admin",
                        "admin@ridemitra.in",
                        "+919800000001",
                        "hashed_secret",
                        UserRole.ADMIN
                )
        );
        assertFalse(UserRole.ADMIN.isPubliclyRegistrable());
        assertTrue(UserRole.PASSENGER.isPubliclyRegistrable());
        assertTrue(UserRole.DRIVER.isPubliclyRegistrable());
        assertThrows(
                InvalidRequestException.class,
                () -> User.createPublicRegistration(
                        "Unassigned Role",
                        "norole@ridemitra.in",
                        "+919800000002",
                        "hashed_secret",
                        null
                )
        );
    }

    @Test
    void userValidationRejectsInvalidEmailPhoneAndBlankFields() {
        User invalidUser = new User(
                " ",
                "not-an-email",
                "abc",
                "",
                null,
                null
        );

        Set<ConstraintViolation<User>> violations = validator.validate(invalidUser);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("fullName")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("email")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("phoneNumber")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("passwordHash")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("role")));
    }

    @Test
    void passengerProfileRequiresPassengerRoleAndDefaultsUnselectedAirport() {
        User passenger = User.createPublicRegistration(
                "Rohan Mehta",
                "rohan@example.com",
                "+919811011223",
                "hashed_pw",
                UserRole.PASSENGER
        );

        PassengerProfile profile = new PassengerProfile(passenger);

        assertTrue(validator.validate(profile).isEmpty());
        assertNull(profile.getPreferredAirportCode());
        assertFalse(profile.isIdentityVerified());
        assertEquals(0, profile.getCompletedRidesCount());

        User driver = User.createPublicRegistration(
                "Manoj Gowda",
                "manoj@example.com",
                "+919845044912",
                "hashed_pw",
                UserRole.DRIVER
        );
        assertThrows(InvalidRequestException.class, () -> new PassengerProfile(driver));
    }

    @Test
    void driverProfileStartsPendingReviewUnavailableAndNeverAutoApproved() {
        User driver = User.createPublicRegistration(
                "Manoj Gowda",
                "manoj@example.com",
                "+919845044912",
                "hashed_pw",
                UserRole.DRIVER
        );

        DriverProfile profile = new DriverProfile(driver, "KA04-20160084912", LocalDate.now().plusYears(5));

        assertTrue(validator.validate(profile).isEmpty());
        assertEquals(DriverVerificationStatus.PENDING_REVIEW, profile.getVerificationStatus());
        assertFalse(profile.isAvailable());
        assertNull(profile.getVerifiedAt());

        assertThrows(InvalidRequestException.class, () -> profile.setAvailable(true));
    }

    @Test
    void driverProfileEnforcesExpiryAndManualApprovalBeforeAvailability() {
        User driver = User.createPublicRegistration(
                "Syed Farooq",
                "farooq@example.com",
                "+919849055667",
                "hashed_pw",
                UserRole.DRIVER
        );

        DriverProfile expiredProfile = new DriverProfile(driver, "TS09-20150039201", LocalDate.now().minusDays(1));
        assertTrue(expiredProfile.isLicenseExpired(LocalDate.now()));
        assertThrows(InvalidRequestException.class, () -> expiredProfile.approve("Attempted", Instant.now()));

        DriverProfile validProfile = new DriverProfile(driver, "KA01-20200012345", LocalDate.now().plusYears(2));
        validProfile.approve("Manually verified by compliance desk", Instant.now());
        assertEquals(DriverVerificationStatus.APPROVED, validProfile.getVerificationStatus());
        assertNotNull(validProfile.getVerifiedAt());

        validProfile.setAvailable(true);
        assertTrue(validProfile.isAvailable());

        validProfile.markExpired("Motor insurance expired");
        assertEquals(DriverVerificationStatus.EXPIRED, validProfile.getVerificationStatus());
        assertFalse(validProfile.isAvailable());
        assertFalse(validProfile.isEligibleForDispatch(null));

        DriverProfile missingExpiryProfile = new DriverProfile(driver, "KA01-20200099999", null);
        assertThrows(InvalidRequestException.class, () -> missingExpiryProfile.approve("Attempted", Instant.now()));
        assertThrows(
                InvalidRequestException.class,
                () -> missingExpiryProfile.setVerificationStatus(DriverVerificationStatus.APPROVED)
        );
        assertThrows(
                InvalidRequestException.class,
                () -> expiredProfile.setVerificationStatus(DriverVerificationStatus.APPROVED)
        );

        DriverProfile rejectableProfile = new DriverProfile(driver, "KA01-20210054321", LocalDate.now().plusYears(1));
        rejectableProfile.approve("Initially approved", Instant.now());
        rejectableProfile.setAvailable(true);
        rejectableProfile.reject("PUC document unreadable");
        assertEquals(DriverVerificationStatus.REJECTED, rejectableProfile.getVerificationStatus());
        assertFalse(rejectableProfile.isAvailable());
        assertNull(rejectableProfile.getVerifiedAt());

        rejectableProfile.approve("Re-approved after resubmission", Instant.now());
        rejectableProfile.setAvailable(true);
        rejectableProfile.setLicenseExpiryDate(LocalDate.now().minusDays(2));
        assertFalse(rejectableProfile.isAvailable());
        assertFalse(rejectableProfile.isEligibleForDispatch(LocalDate.now()));
    }

    @Test
    void profileBeanValidationRejectsInvalidValues() {
        User passenger = User.createPublicRegistration(
                "Neha Kapoor",
                "neha@example.com",
                "+919822011223",
                "hashed_pw",
                UserRole.PASSENGER
        );
        PassengerProfile invalidPassenger = new PassengerProfile(passenger);
        invalidPassenger.setEmergencyContactPhone("invalid");
        invalidPassenger.setAverageRating(new BigDecimal("5.50"));
        invalidPassenger.setCompletedRidesCount(-1);

        Set<ConstraintViolation<PassengerProfile>> passengerViolations = validator.validate(invalidPassenger);
        assertTrue(passengerViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("emergencyContactPhone")));
        assertTrue(passengerViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("averageRating")));
        assertTrue(passengerViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("completedRidesCount")));

        User driver = User.createPublicRegistration(
                "Vikram Singh",
                "vikram@example.com",
                "+919833011223",
                "hashed_pw",
                UserRole.DRIVER
        );
        DriverProfile invalidDriver = new DriverProfile(driver, " ", null);
        invalidDriver.setAverageRating(new BigDecimal("-0.10"));
        invalidDriver.setCompletedRidesCount(-3);

        Set<ConstraintViolation<DriverProfile>> driverViolations = validator.validate(invalidDriver);
        assertTrue(driverViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("licenseNumber")));
        assertTrue(driverViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("licenseExpiryDate")));
        assertTrue(driverViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("averageRating")));
        assertTrue(driverViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("completedRidesCount")));
    }

    @Test
    void jpaDatabaseConstraintsAndBaseEntityInheritanceAreConfiguredCorrectly() throws NoSuchFieldException {
        assertTrue(BaseEntity.class.isAssignableFrom(User.class));
        assertTrue(BaseEntity.class.isAssignableFrom(PassengerProfile.class));
        assertTrue(BaseEntity.class.isAssignableFrom(DriverProfile.class));

        Table userTable = User.class.getAnnotation(Table.class);
        assertEquals("users", userTable.name());
        assertTrue(Arrays.stream(userTable.uniqueConstraints())
                .map(UniqueConstraint::columnNames)
                .flatMap(Arrays::stream)
                .toList()
                .containsAll(List.of("email", "phone_number")));

        Column emailColumn = User.class.getDeclaredField("email").getAnnotation(Column.class);
        assertFalse(emailColumn.nullable());

        Column phoneColumn = User.class.getDeclaredField("phoneNumber").getAnnotation(Column.class);
        assertFalse(phoneColumn.nullable());

        Table passengerTable = PassengerProfile.class.getAnnotation(Table.class);
        assertEquals("passenger_profiles", passengerTable.name());
        assertTrue(Arrays.stream(passengerTable.uniqueConstraints())
                .map(UniqueConstraint::columnNames)
                .flatMap(Arrays::stream)
                .toList()
                .contains("user_id"));

        OneToOne passengerOneToOne = PassengerProfile.class.getDeclaredField("user").getAnnotation(OneToOne.class);
        JoinColumn passengerJoinColumn = PassengerProfile.class.getDeclaredField("user").getAnnotation(JoinColumn.class);
        assertNotNull(passengerOneToOne);
        assertFalse(passengerOneToOne.optional());
        assertEquals("user_id", passengerJoinColumn.name());
        assertFalse(passengerJoinColumn.nullable());

        Table driverTable = DriverProfile.class.getAnnotation(Table.class);
        assertEquals("driver_profiles", driverTable.name());
        assertTrue(Arrays.stream(driverTable.uniqueConstraints())
                .map(UniqueConstraint::columnNames)
                .flatMap(Arrays::stream)
                .toList()
                .containsAll(List.of("user_id", "license_number")));

        OneToOne driverOneToOne = DriverProfile.class.getDeclaredField("user").getAnnotation(OneToOne.class);
        JoinColumn driverJoinColumn = DriverProfile.class.getDeclaredField("user").getAnnotation(JoinColumn.class);
        assertNotNull(driverOneToOne);
        assertFalse(driverOneToOne.optional());
        assertEquals("user_id", driverJoinColumn.name());
        assertFalse(driverJoinColumn.nullable());

        assertFalse(DriverProfile.class.getDeclaredField("licenseNumber").getAnnotation(Column.class).nullable());
        assertFalse(DriverProfile.class.getDeclaredField("licenseExpiryDate").getAnnotation(Column.class).nullable());
        assertFalse(DriverProfile.class.getDeclaredField("verificationStatus").getAnnotation(Column.class).nullable());
    }
}
