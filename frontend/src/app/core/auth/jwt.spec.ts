import { rolesFromToken } from './jwt';

function tokenWith(claims: object): string {
  const b64 = (s: string) => btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${b64('{"alg":"RS256"}')}.${b64(JSON.stringify(claims))}.signature`;
}

describe('rolesFromToken', () => {
  it('reads the roles claim', () => {
    expect(rolesFromToken(tokenWith({ sub: 'u1', roles: ['MANAGER', 'ADMIN'] }))).toEqual(['MANAGER', 'ADMIN']);
  });

  it('returns no roles for a missing, malformed or role-less token', () => {
    expect(rolesFromToken(null)).toEqual([]);
    expect(rolesFromToken('not-a-token')).toEqual([]);
    expect(rolesFromToken(tokenWith({ sub: 'u1' }))).toEqual([]);
  });
});
