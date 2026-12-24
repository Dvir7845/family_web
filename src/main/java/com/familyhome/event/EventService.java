package com.familyhome.event;

import com.familyhome.exception.BusinessRuleException;
import com.familyhome.exception.ResourceNotFoundException;
import com.familyhome.member.AppUser;
import com.familyhome.member.AppUserRepository;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EventService {
    private final EventRepository eventRepository;
    private final AppUserRepository userRepository;

    public EventService(EventRepository eventRepository, AppUserRepository userRepository) {
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
    }

    public Page<EventResponse> getEvents(Pageable pageable) {
        return eventRepository.findAll(pageable).map(EventResponse::from);
    }

    public EventResponse getEventById(long id) {
        return eventRepository
                .findById(id)
                .map(EventResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found"));
    }

    @Transactional
    public EventResponse createEvent(EventRequest request) {
        Set<AppUser> invitedUsers = resolveInvitedUsers(request.invitedUserIds());
        Event event = new Event(request.description().trim(), request.eventDate(), invitedUsers);
        return EventResponse.from(eventRepository.save(event));
    }

    @Transactional
    public EventResponse updateEvent(long id, EventRequest request) {
        Event event =
                eventRepository
                        .findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Event not found"));

        Set<AppUser> invitedUsers = resolveInvitedUsers(request.invitedUserIds());
        event.updateDetails(request.description().trim(), request.eventDate(), invitedUsers);

        return EventResponse.from(event);
    }

    @Transactional
    public void deleteEvent(long id) {
        Event event =
                eventRepository
                        .findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Event not found"));

        eventRepository.delete(event);
    }

    @Transactional
    public void addInvitedUser(long eventId, Long userId) {
        Event event =
                eventRepository
                        .findById(eventId)
                        .orElseThrow(() -> new ResourceNotFoundException("Event not found"));

        AppUser user =
                userRepository
                        .findById(userId)
                        .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        event.addInvitedUser(user);
    }

    private Set<AppUser> resolveInvitedUsers(List<Long> invitedUserIds) {
        Set<Long> uniqueUserIds = new LinkedHashSet<>(invitedUserIds);
        Set<AppUser> invitedUsers = new LinkedHashSet<>(userRepository.findAllById(uniqueUserIds));
        Set<Long> foundIds = invitedUsers.stream().map(AppUser::getId).collect(Collectors.toSet());
        for (Long userId : uniqueUserIds) {
            if (!foundIds.contains(userId)) {
                throw new BusinessRuleException(
                        "Invited user with ID " + userId + " does not exist");
            }
        }
        return invitedUsers;
    }
}
