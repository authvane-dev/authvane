export interface JwtHeader {
  alg: string;
  kid: string;
  typ?: string;
}

export interface AccessTokenClaims {
  iss: string;
  sub: string;
  exp: number;
  iat: number;
  app_id?: string;
  tenant_id?: string;
  client_id?: string;
  roles?: string[];
  role_ids?: string[];
}

export function decodeJwt(token: string): { header: JwtHeader; claims: AccessTokenClaims } {
  const [header, payload] = token.split('.');
  return {
    header: JSON.parse(Buffer.from(header, 'base64url').toString('utf8')) as JwtHeader,
    claims: JSON.parse(Buffer.from(payload, 'base64url').toString('utf8')) as AccessTokenClaims,
  };
}
