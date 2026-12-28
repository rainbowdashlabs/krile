{ pkgs ? import <nixpkgs> { }, ... }:

pkgs.mkShell {
  packages = [ pkgs.nodejs_24 ];
  PLAYWRIGHT_BROWSERS_PATH = pkgs.playwright-driver.browsers;
  PLAYWRIGHT_SKIP_VALIDATE_HOST_REQUIREMENTS = "true";
}
