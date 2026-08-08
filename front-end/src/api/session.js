let accessToken = ''

export const session = {
  getAccessToken: () => accessToken,
  setAccessToken: (token) => { accessToken = token || '' },
  getRefreshToken: () => sessionStorage.getItem('cargo.refreshToken') || '',
  setRefreshToken: (token) => token ? sessionStorage.setItem('cargo.refreshToken', token) : sessionStorage.removeItem('cargo.refreshToken'),
  clear: () => { accessToken = ''; sessionStorage.removeItem('cargo.refreshToken') },
}
