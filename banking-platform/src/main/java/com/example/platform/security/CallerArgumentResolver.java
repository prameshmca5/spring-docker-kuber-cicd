package com.example.platform.security;

import com.example.platform.web.BankingException;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** Supplies {@link Caller} parameters from the gateway's identity headers. */
public class CallerArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return Caller.class.equals(parameter.getParameterType());
    }

    @Override
    public Caller resolveArgument(MethodParameter parameter, ModelAndViewContainer mav, NativeWebRequest request,
                                  WebDataBinderFactory binderFactory) {
        String id = request.getHeader(Caller.USER_ID_HEADER);
        if (id == null || id.isBlank()) {
            throw new BankingException.Unauthorized("Sign in required");
        }
        try {
            return new Caller(Long.valueOf(id.trim()), request.getHeader(Caller.ROLE_HEADER));
        } catch (NumberFormatException e) {
            throw new BankingException.Unauthorized("Sign in required");
        }
    }
}
