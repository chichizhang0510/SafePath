package com.safepathjdbc.service;

import com.safepathjdbc.dao.AppUserDao;
import com.safepathjdbc.dto.CreateUserRequest;
import com.safepathjdbc.model.AppUser;
import com.safepathjdbc.security.PasswordHasher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    AppUserDao dao;

    @Test
    void createHashesPassword() throws Exception {
        when(dao.create(any(AppUser.class))).thenAnswer(inv -> {
            AppUser u = inv.getArgument(0);
            u.setUserId(42);
            return u;
        });

        CreateUserRequest req = new CreateUserRequest();
        req.setEmail("Ada@Example.com");
        req.setPassword("password123");

        UserService svc = new UserService(dao);
        svc.create(req);

        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(dao).create(captor.capture());
        AppUser saved = captor.getValue();
        assertTrue(saved.getEmail().equals("ada@example.com"));
        assertTrue(PasswordHasher.verify("password123", saved.getPasswordHash()));
    }

    @Test
    void rejectsShortPassword() {
        CreateUserRequest req = new CreateUserRequest();
        req.setEmail("a@b.co");
        req.setPassword("short");
        assertThrows(IllegalArgumentException.class, () -> new UserService(dao).create(req));
    }
}
