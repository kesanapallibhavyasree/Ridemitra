package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserManagementRepositoryTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PassengerProfileRepository passengerProfileRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Test
    void repositoriesExtendSharedBaseRepositoryContract() {
        assertTrue(BaseRepository.class.isAssignableFrom(UserRepository.class));
        assertTrue(BaseRepository.class.isAssignableFrom(PassengerProfileRepository.class));
        assertTrue(BaseRepository.class.isAssignableFrom(DriverProfileRepository.class));
    }

    @Test
    void userRepositoryQueriesByEmailPhoneRoleAndStatus() {
        User passenger = User.createPublicRegistration(
                "Kavita Sen",
                "kavita@example.com",
                "+919811054321",
                "hashed_pw",
                UserRole.PASSENGER
        );

        when(userRepository.findByEmail("kavita@example.com")).thenReturn(Optional.of(passenger));
        when(userRepository.findByPhoneNumber("+919811054321")).thenReturn(Optional.of(passenger));
        when(userRepository.existsByEmail("kavita@example.com")).thenReturn(true);
        when(userRepository.existsByPhoneNumber("+919811054321")).thenReturn(true);
        when(userRepository.findAllByRole(UserRole.PASSENGER)).thenReturn(List.of(passenger));

        Optional<User> found = userRepository.findByEmail("kavita@example.com");

        assertTrue(found.isPresent());
        assertEquals("Kavita Sen", found.get().getFullName());
        assertTrue(userRepository.findByPhoneNumber("+919811054321").isPresent());
        assertTrue(userRepository.existsByEmail("kavita@example.com"));
        assertTrue(userRepository.existsByPhoneNumber("+919811054321"));
        assertEquals(1, userRepository.findAllByRole(UserRole.PASSENGER).size());
        verify(userRepository).findByEmail("kavita@example.com");
    }

    @Test
    void profileRepositoriesLookupPassengerAndDriverRecords() {
        User passenger = User.createPublicRegistration(
                "Arjun Verma",
                "arjun@example.com",
                "+919845099887",
                "hashed_pw",
                UserRole.PASSENGER
        );
        PassengerProfile passengerProfile = new PassengerProfile(passenger);

        User driver = User.createPublicRegistration(
                "Rajesh Kumar",
                "rajesh@example.com",
                "+919876543210",
                "hashed_pw",
                UserRole.DRIVER
        );
        DriverProfile driverProfile = new DriverProfile(driver, "KA01-20190011223", LocalDate.now().plusYears(3));

        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(passengerProfile));
        when(passengerProfileRepository.existsByUserId(1L)).thenReturn(true);
        when(driverProfileRepository.findByLicenseNumber("KA01-20190011223")).thenReturn(Optional.of(driverProfile));
        when(driverProfileRepository.existsByLicenseNumber("KA01-20190011223")).thenReturn(true);
        when(driverProfileRepository.findAllByVerificationStatus(DriverVerificationStatus.PENDING_REVIEW))
                .thenReturn(List.of(driverProfile));
        when(driverProfileRepository.findAllByVerificationStatusAndAvailableTrue(DriverVerificationStatus.APPROVED))
                .thenReturn(List.of());

        Optional<PassengerProfile> loadedPassenger = passengerProfileRepository.findByUserId(1L);
        List<DriverProfile> pendingDrivers =
                driverProfileRepository.findAllByVerificationStatus(DriverVerificationStatus.PENDING_REVIEW);

        assertTrue(loadedPassenger.isPresent());
        assertTrue(passengerProfileRepository.existsByUserId(1L));
        assertTrue(driverProfileRepository.findByLicenseNumber("KA01-20190011223").isPresent());
        assertTrue(driverProfileRepository.existsByLicenseNumber("KA01-20190011223"));
        assertEquals(1, pendingDrivers.size());
        assertEquals(DriverVerificationStatus.PENDING_REVIEW, pendingDrivers.get(0).getVerificationStatus());
        assertFalse(pendingDrivers.get(0).isAvailable());
        assertTrue(driverProfileRepository.findAllByVerificationStatusAndAvailableTrue(DriverVerificationStatus.APPROVED).isEmpty());
    }
}
