package link.devfor.oreumcert.auth;

import link.devfor.oreumcert.member.MemberRole;

public record CurrentActor(String userRef, MemberRole role, boolean demoHeaderFallback) {
    public boolean isAdmin() { return role == MemberRole.ADMIN; }
}
