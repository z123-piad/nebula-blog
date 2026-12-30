export default defineEventHandler(async event => {
  await consoleAdmin(event)
  return readTraffic()
})
