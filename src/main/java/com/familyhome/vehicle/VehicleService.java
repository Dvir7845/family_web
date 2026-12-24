package com.familyhome.vehicle;

import com.familyhome.exception.BusinessRuleException;
import com.familyhome.exception.ForbiddenOperationException;
import com.familyhome.exception.ResourceNotFoundException;
import com.familyhome.member.AppUser;
import com.familyhome.member.Role;
import com.familyhome.security.AuthService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VehicleService {
    private final VehicleRepository vehicles;
    private final VehicleBookingRepository bookings;
    private final Clock clock;
    private final AuthService authService;

    public VehicleService(
            VehicleRepository vehicles,
            VehicleBookingRepository bookings,
            Clock clock,
            AuthService authService) {
        this.vehicles = vehicles;
        this.bookings = bookings;
        this.clock = clock;
        this.authService = authService;
    }

    @PreAuthorize("@auth.isDriver(authentication)")
    public List<VehicleResponse> list() {
        return vehicles.findAll().stream().map(VehicleResponse::from).toList();
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN') && @auth.isDriver(authentication)")
    public VehicleResponse create(String name) {
        return VehicleResponse.from(vehicles.save(new Vehicle(name.trim())));
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN') && @auth.isDriver(authentication)")
    public void delete(Long id) {
        Vehicle vehicle =
                vehicles.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        bookings.deleteAllByVehicleId(id);
        bookings.flush();
        vehicles.delete(vehicle);
    }

    @PreAuthorize("@auth.isDriver(authentication)")
    public List<BookingResponse> month(String monthParam) {
        YearMonth parsed = parseMonth(monthParam);
        return bookings
                .findByDateBetweenOrderByDateAsc(parsed.atDay(1), parsed.atEndOfMonth())
                .stream()
                .map(BookingResponse::from)
                .toList();
    }

    private YearMonth parseMonth(String monthParam) {
        YearMonth parsed;
        try {
            parsed = YearMonth.parse(monthParam);
        } catch (DateTimeParseException e) {
            throw new BusinessRuleException("Invalid month");
        }
        if (parsed.getYear() < 1 || parsed.getYear() > 9999) {
            throw new BusinessRuleException("Invalid year");
        }
        return parsed;
    }

    @Transactional
    @PreAuthorize("@auth.isDriver(authentication)")
    public BookingResponse book(Long vehicleId, LocalDate date, VehicleBooking.Slot slot) {
        AppUser user = authService.requireCurrentUser();
        if (date.isBefore(LocalDate.now(clock)))
            throw new BusinessRuleException("Cannot book past dates");
        Vehicle vehicle =
                vehicles.findById(vehicleId)
                        .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        return BookingResponse.from(
                bookings.saveAndFlush(new VehicleBooking(vehicle, user, date, slot)));
    }

    @Transactional
    @PreAuthorize("@auth.isDriver(authentication)")
    public void cancel(Long id) {
        AppUser user = authService.requireCurrentUser();
        VehicleBooking booking =
                bookings.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (!booking.getUser().getId().equals(user.getId()) && !user.getRole().equals(Role.ADMIN))
            throw new ForbiddenOperationException("Cannot cancel booking");
        bookings.delete(booking);
    }
}
