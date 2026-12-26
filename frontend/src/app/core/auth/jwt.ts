/** Reads the roles claim from an access token. The signature is checked by the gateway, not here. */
export function rolesFromToken(token: string | null | undefined): string[] {
  if (!token) {
    return [];
  }
  try {
    const payload = token.split('.')[1];
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    const claims = JSON.parse(json) as { roles?: unknown };
    return Array.isArray(claims.roles) ? claims.roles.filter((r): r is string => typeof r === 'string') : [];
  } catch {
    return [];
  }
}
