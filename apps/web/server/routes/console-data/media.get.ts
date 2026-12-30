export default defineEventHandler(async event=>{
  await consoleAdmin(event,true)
  return mediaRows()
})
