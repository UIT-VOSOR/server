package vosor.server.common.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import vosor.server.common.AccountStatus;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.UserRole;
import vosor.server.common.Viewer;
import vosor.server.common.Visibility;

import static org.assertj.core.api.Assertions.assertThat;

class ViewerArgumentResolverTests {

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void missingOrAnonymousAuthenticationIsGuest() {
		assertThat(resolve(null).visibleLevels()).containsExactly(Visibility.PUBLIC);
		assertThat(resolve(new AnonymousAuthenticationToken("key", "anonymousUser",
				AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"))).visibleLevels())
				.containsExactly(Visibility.PUBLIC);
	}

	@Test
	void usesAuthenticatedUser() {
		AuthenticatedUser user = new AuthenticatedUser(5, UserRole.SPONSOR, AccountStatus.NORMAL, true, 1);

		Viewer viewer = resolve(UsernamePasswordAuthenticationToken.authenticated(user, null, null));

		assertThat(viewer.accountId()).isEqualTo(5);
		assertThat(viewer.canView(Visibility.VERIFIED_ONLY, 6)).isTrue();
	}

	private static Viewer resolve(Authentication authentication) {
		SecurityContextHolder.getContext().setAuthentication(authentication);
		return new ViewerArgumentResolver().resolveArgument(null, null, null, null);
	}

}
