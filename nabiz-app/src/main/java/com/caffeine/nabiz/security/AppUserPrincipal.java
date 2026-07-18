package com.caffeine.nabiz.security;

import com.caffeine.nabiz.model.AppUser;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.List;

// Spring'in User'ini genisletir; ekstra olarak customerId tasir. Boylece web
// controller'lari giris yapan kullaniciyi @AuthenticationPrincipal ile alip
// dogrudan sepetini/siparislerini sorgulayabilir - ayrica DB'ye gitmeye gerek yok.
// Admin'in customer'i olmayabilir; o durumda customerId null'dir.
public class AppUserPrincipal extends User {

    private final Long customerId;

    public AppUserPrincipal(AppUser user) {
        super(user.getUsername(),
              user.getPasswordHash(),
              user.isEnabled(),
              true, true, true,
              List.of(new SimpleGrantedAuthority(user.getRole().name())));
        this.customerId = user.getCustomer() == null ? null : user.getCustomer().getId();
    }

    public Long getCustomerId() {
        return customerId;
    }
}
