// Static site: everything under docs/ is served as-is.
export default {
  async fetch(request, env) {
    return env.ASSETS.fetch(request);
  }
};
