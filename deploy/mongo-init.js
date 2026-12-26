db.createUser({
  user: 'peel',
  pwd: process.env.PEEL_MONGO_APP_PASSWORD,
  roles: [{ role: 'readWrite', db: 'peel' }],
})
