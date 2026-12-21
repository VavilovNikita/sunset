package com.sunsetbeach.controller;

import com.sunsetbeach.model.Role;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.service.MedicalCertificateService;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Who the signed-in member of staff is for sick leave and attendance data: the HR job function (an authority of
 * its own, never part of the role ladder) or the ADMIN role. A MANAGER holds neither. The certificate routes admit
 * only these; what is left to say here is that only ADMIN deletes.
 */
final class CertificateAccess {

    private CertificateAccess() {}

    static MedicalCertificateService.Access ofCaller() {
        return new MedicalCertificateService.Access(isAdmin());
    }

    static boolean isAdminOrHr() {
        return isAdmin() || SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> "FUNCTION_HR".equals(a.getAuthority()));
    }

    private static boolean isAdmin() {
        return ((StaffPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).role() == Role.ADMIN;
    }
}
