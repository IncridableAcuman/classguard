//go:build windows

package sysinfo

import (
	"fmt"

	"golang.org/x/sys/windows"
)

// OS is the system name of the enrollment request.
const OS = "windows"

// OSVersion is major.minor.build, for example 10.0.19045 (Windows 10 22H2) or 10.0.26100 (Windows 11 24H2).
func OSVersion() string {
	v := windows.RtlGetVersion()
	return fmt.Sprintf("%d.%d.%d", v.MajorVersion, v.MinorVersion, v.BuildNumber)
}

// CurrentSession is the account of the console session now, or nil when nobody is signed in there. The service
// runs as SYSTEM, which may read the session's token (WTSQueryUserToken).
func CurrentSession() (*Session, error) {
	id := windows.WTSGetActiveConsoleSessionId()
	if id == 0xFFFFFFFF {
		return nil, nil
	}
	var token windows.Token
	if err := windows.WTSQueryUserToken(id, &token); err != nil {
		if err == windows.ERROR_NO_TOKEN {
			return nil, nil // the sign-in screen: nobody is signed in
		}
		return nil, err
	}
	defer token.Close()
	user, err := token.GetTokenUser()
	if err != nil {
		return nil, err
	}
	name, domain, _, err := user.User.Sid.LookupAccount("")
	if err != nil {
		return nil, err
	}
	admin, err := inAdministrators(token)
	if err != nil {
		return nil, err
	}
	return &Session{Account: domain + `\` + name, Administrator: admin}, nil
}

// inAdministrators looks for BUILTIN\Administrators among the token's groups with any attributes: under UAC the
// group is present but only "for deny", and the account can still raise itself to an administrator.
func inAdministrators(token windows.Token) (bool, error) {
	admins, err := windows.CreateWellKnownSid(windows.WinBuiltinAdministratorsSid)
	if err != nil {
		return false, err
	}
	groups, err := token.GetTokenGroups()
	if err != nil {
		return false, err
	}
	for _, g := range groups.AllGroups() {
		if g.Sid.Equals(admins) {
			return true, nil
		}
	}
	return false, nil
}
