const encode = (value) =>
  btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');

/** An unsigned access token with the claims the frontend reads. `expiresIn` is in seconds. */
export const makeToken = ({ username = 'asha', role = 'CUSTOMER', userId = 7, expiresIn = 900 } = {}) =>
  [
    encode({ alg: 'none' }),
    encode({ sub: username, role, userId, exp: Math.floor(Date.now() / 1000) + expiresIn }),
    'signature',
  ].join('.');

/** Puts a signed-in session in localStorage, as a page reload would find it. */
export const saveSession = (claims) => {
  const token = makeToken(claims);
  localStorage.setItem('bakery_token', token);
  return token;
};
