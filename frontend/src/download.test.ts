import { afterEach, describe, expect, it, vi } from 'vitest'
import { downloadEvidence, resetApiStateForTests } from './api'

afterEach(() => {
  resetApiStateForTests()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

async function downloadedName(contentDisposition: string): Promise<string> {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('data', {
    headers: { 'Content-Disposition': contentDisposition },
  })))
  URL.createObjectURL = vi.fn(() => 'blob:evidence')
  URL.revokeObjectURL = vi.fn()
  let name = ''
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
    name = this.download
  })
  await downloadEvidence('evidence-id')
  return name
}

describe('evidence download filename', () => {
  it('prefers the UTF-8 filename* over the quoted fallback', async () => {
    await expect(downloadedName(
      'attachment; filename="r?sum?.log"; filename*=UTF-8\'\'r%C3%A9sum%C3%A9.log',
    )).resolves.toBe('résumé.log')
  })

  it('ignores an encoded-word fallback', async () => {
    await expect(downloadedName(
      'attachment; filename="=?UTF-8?Q?server.log?="; filename*=UTF-8\'\'server.log',
    )).resolves.toBe('server.log')
  })

  it('reads a plain quoted filename, including a semicolon', async () => {
    await expect(downloadedName('attachment; filename="db;primary.log"'))
      .resolves.toBe('db;primary.log')
  })
})
