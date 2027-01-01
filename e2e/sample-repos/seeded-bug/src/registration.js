const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Keeps registered users in memory. */
export class Registration {
  #users = new Map();

  register({ email, name }) {
    const address = email.trim();
    if (!EMAIL.test(address)) {
      throw new Error('INVALID_EMAIL');
    }
    if (this.#users.has(address)) {
      throw new Error('EMAIL_TAKEN');
    }
    const user = { email: address, name: name.trim() };
    this.#users.set(address, user);
    return user;
  }

  get count() {
    return this.#users.size;
  }
}
