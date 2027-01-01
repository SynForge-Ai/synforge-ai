import type { components } from './generated/schema';

/** Named access to the generated OpenAPI schemas. Never write API shapes by hand. */
export type Schemas = components['schemas'];
