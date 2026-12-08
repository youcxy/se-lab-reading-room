package com.studyroom.web;

import com.studyroom.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SessionAuth {
    private static final String USER_ID = "studyroom.userId";
    private final UserService users;

    public SessionAuth(UserService users) {
        this.users = users;
    }

    public void login(HttpServletRequest request, long userId) {
        logout(request);
        request.getSession().setAttribute(USER_ID, userId);
    }

    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    public UserService.User requireUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(USER_ID) instanceof Long userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        return users.require(userId);
    }

    public UserService.User requireManager(HttpServletRequest request) {
        UserService.User user = requireUser(request);
        if (!"MANAGER".equals(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "仅店长可执行此操作");
        }
        return user;
    }
}
