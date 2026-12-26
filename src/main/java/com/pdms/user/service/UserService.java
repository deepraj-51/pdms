
package com.pdms.user.service;

import com.pdms.common.exception.BadRequestException;
import com.pdms.user.entity.Role;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.user.dto.CreateUserRequest;
import com.pdms.user.dto.UserResponse;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {

        if (request.role() == Role.TPO_VOLUNTEER) {
            throw new BadRequestException("Volunteer accounts are not supported");
        }
        String email = request.email().trim();

        // Check whether the email already exists
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException(
                    "An account with this email already exists"
            );
        }

        // Create a new user entity
        User user = User.createInvitedUser(
                email,
                request.role()
        );

        // Save user in PostgreSQL
        User savedUser = userRepository.save(user);

        // Convert entity into response DTO
        return mapToResponse(savedUser);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {

        User user = userRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User not found with id: " + id
                        )
                );

        return mapToResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserByEmail(String email) {

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User not found"
                        )
                );

        return mapToResponse(user);
    }

    private UserResponse mapToResponse(User user) {

        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.isProfileConfigured(),
                user.getCreatedAt()
        );
    }
}
