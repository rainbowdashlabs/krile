{ pkgs ? import <nixpkgs> { }, ... }:

let
  jdk = pkgs.jdk25;
  gradle = pkgs.gradle.override { java = jdk; };
in
pkgs.mkShell {
  packages = [ jdk gradle pkgs.nodejs_24 ];
  PLAYWRIGHT_BROWSERS_PATH = pkgs.playwright-driver.browsers;
  PLAYWRIGHT_SKIP_VALIDATE_HOST_REQUIREMENTS = "true";
}
