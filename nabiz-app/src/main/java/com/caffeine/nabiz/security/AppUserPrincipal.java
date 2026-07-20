package com.caffeine.nabiz.security;

import com.caffeine.nabiz.model.entity.AppUser;
import lombok.Getter;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.List;

// Spring'in User'ini genisletir; domain kullanicisinin id'sini de tasir. Boylece web
// controller'lari giris yapan kullaniciyi @AuthenticationPrincipal ile alip
// dogrudan sepetini/siparislerini sorgulayabilir - ayrica DB'ye gitmeye gerek yok.
@Getter
public class AppUserPrincipal extends User {

    private final Long userId;

    public AppUserPrincipal(AppUser user) {
        super(user.getUsername(),
              user.getPasswordHash(),
              user.isEnabled(),
              true, true, true,
              List.of(new SimpleGrantedAuthority(user.getRole().name())));
        this.userId = user.getId();
    }
}
