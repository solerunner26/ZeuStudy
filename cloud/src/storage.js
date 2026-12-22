// The live server keeps published files in Workers KV, because R2 is not switched on in the account.
// This gives KV the three R2 calls the rest of the code uses. With an R2 binding (PACKS) nothing changes.
export function withStorage(env) {
  if (env.PACKS || !env.PACKS_KV) return env;
  const kv = env.PACKS_KV;
  const PACKS = {
    async get(key) {
      const { value, metadata } = await kv.getWithMetadata(key, 'stream');
      return value ? { body: value, customMetadata: metadata || {} } : null;
    },
    async head(key) {
      const { value, metadata } = await kv.getWithMetadata(key, 'stream');
      if (!value) return null;
      await value.cancel();
      return { customMetadata: metadata || {} };
    },
    put: (key, data, o = {}) => kv.put(key, data, { metadata: o.customMetadata || {} }),
  };
  return Object.assign(Object.create(env), { PACKS });
}
