package com.studyroom.web;

import com.studyroom.common.GlobalExceptionHandler;
import com.studyroom.service.ClockService;
import com.studyroom.service.DashboardService;
import com.studyroom.service.PricingService;
import com.studyroom.service.ReservationService;
import com.studyroom.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SessionAuthorizationTest {
    private final UserService users = mock(UserService.class);
    private final PricingService pricing = mock(PricingService.class);
    private final DashboardService dashboard = mock(DashboardService.class);
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        SessionAuth auth = new SessionAuth(users);
        mvc = MockMvcBuilders.standaloneSetup(
                        new AuthController(users, mock(ClockService.class), auth, mock(ReservationService.class)),
                        new PricingController(pricing, auth),
                        new DashboardController(dashboard, auth))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void anonymousRequestsRequireLogin() throws Exception {
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/pricing/adjust")).andExpect(status().isUnauthorized());
        verifyNoInteractions(pricing, dashboard);
    }

    @Test
    void memberCannotReadManagerDataOrAdjustWithSomeoneElsesId() throws Exception {
        MockHttpSession member = login(1, "MEMBER");
        mvc.perform(get("/api/dashboard/orders").session(member)).andExpect(status().isForbidden());
        mvc.perform(get("/api/pricing/status").session(member)).andExpect(status().isForbidden());
        mvc.perform(get("/api/pricing/changes/export").session(member)).andExpect(status().isForbidden());
        mvc.perform(post("/api/pricing/adjust").session(member)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"operatorId\":6}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(pricing, dashboard);
    }

    @Test
    void managerCanAdjustUsingSessionIdentityAndLogout() throws Exception {
        MockHttpSession manager = login(6, "MANAGER");
        mvc.perform(post("/api/pricing/adjust").session(manager)).andExpect(status().isOk());
        verify(pricing).apply(6, "Tester");
        mvc.perform(post("/api/auth/logout").session(manager)).andExpect(status().isOk());
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
    }

    private MockHttpSession login(long id, String role) throws Exception {
        UserService.User user = new UserService.User(id, "tester", "Tester", role, 100, BigDecimal.TEN, null, null);
        when(users.login("tester", "password")).thenReturn(user);
        when(users.require(id)).thenReturn(user);
        MockHttpSession session = (MockHttpSession) mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"login\":\"tester\",\"password\":\"password\"}"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }
}
