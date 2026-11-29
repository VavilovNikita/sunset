package com.sunsetbeach.controller;

import com.sunsetbeach.model.Role;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.service.MedicalCertificateService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * What the signed-in member of staff may do with medical certificates: the HR job function (an authority of its
 * own, never part of the role ladder) or the ADMIN role handle files and read notes and file names; only ADMIN
 * deletes. A MANAGER holds neither.
 */
final class CertificateAccess {

    private CertificateAccess() {}

    static MedicalCertificateService.Access ofCaller() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = ((StaffPrincipal) authentication.getPrincipal()).role() == Role.ADMIN;
        boolean hr = authentication.getAuthorities().stream().anyMatch(a -> "FUNCTION_HR".equals(a.getAuthority()));
        return new MedicalCertificateService.Access(admin || hr, admin);
    }
}
