# Validate each shaded distribution against its compiled loader and the resources Maven tested.
require 'json'
require 'open3'
require 'yaml'

def output(*command)
  text, status = Open3.capture2(*command)
  abort "Failed to read artifact with #{command.join(' ')}" unless status.success?
  text
end

def check(document, expected, *path)
  actual = document.dig(*path)
  abort "#{path.join('.')} expected #{expected.inspect}, found #{actual.inspect}" unless expected === actual
end

def reject_keys(value, forbidden)
  case value
  when Hash
    value.each do |key, child|
      abort "Unsupported config key #{key.inspect}" if forbidden.include?(key)
      reject_keys(child, forbidden)
    end
  when Array
    value.each { |child| reject_keys(child, forbidden) }
  end
end

abort 'Usage: check-platform-jar.rb <platform> <plugin.jar> <project version>' unless ARGV.size == 3
platform, jar, version = ARGV
abort 'Empty Maven project version' if version.empty?
descriptor, main, loader = {
  'bukkit' => %w[plugin.yml jp.wolfx.mceew.MCEEW jp.wolfx.mceew.ConfigManager],
  'velocity' => %w[velocity-plugin.json jp.wolfx.mceew.velocity.MCEEWVelocity jp.wolfx.mceew.velocity.VelocityConfigLoader],
  'bungeecord' => %w[bungee.yml jp.wolfx.mceew.bungeecord.MCEEWBungeeCord jp.wolfx.mceew.bungeecord.BungeeConfigLoader]
}.fetch(platform)

entries = output('zipinfo', '-1', jar).lines(chomp: true).tally
descriptors = %w[plugin.yml velocity-plugin.json bungee.yml]
descriptors.each { |file| check(entries, file == descriptor ? 1 : nil, file) }
check(entries, 1, 'config.yml')
check(entries, 1, main.tr('.', '/') + '.class')

raw = output('unzip', '-p', jar, descriptor)
metadata = platform == 'velocity' ? JSON.parse(raw) : YAML.safe_load(raw)
check(metadata, 'MCEEW', 'name')
check(metadata, main, 'main')
check(metadata, version, 'version')
check(metadata, 'mceew', 'id') if platform == 'velocity'

config_text = output('unzip', '-p', jar, 'config.yml')
config = YAML.safe_load(config_text)
bukkit = platform == 'bukkit'
version_key = bukkit ? 'config-version' : 'platform_config_version'
constant = bukkit ? 'CURRENT_CONFIG_VERSION' : 'CURRENT_PLATFORM_CONFIG_VERSION'
bytecode = output('javap', '-classpath', jar, '-p', '-constants', loader)
schema = bytecode[/\bstatic final int #{constant} = ([1-9]\d*);$/, 1]
abort "Missing schema constant #{loader}.#{constant}" unless schema
check(config, Integer, version_key)
check(config, Integer(schema), version_key)
check(config, bukkit ? 11 : 1, version_key)
check(config, 'auto', 'language')

intensity_feeds = %w[jma_eew cwa_eew sc_eew cq_eew cenc_eew jma_eqlist cenc_eqlist]
check(config, intensity_feeds.to_h { |feed| [feed, nil] }, 'minimum_intensity')
switch_path = bukkit ? [] : %w[global sources]
%w[enable_jp enable_sc enable_fj enable_cwa enable_cenceew enable_cq enable_jma_tsunami enable_jma_special_eq].each do |key|
  check(config, true, *switch_path, key)
end

if bukkit
  check(metadata, true, 'folia-supported')
  abort 'Expected Bukkit API version 1.13' unless metadata.fetch('api-version').to_s == '1.13'
  %w[tsunami special].each { |key| check(metadata, true, 'permissions', "mceew.notify.jma.#{key}", 'default') }
  %w[broadcast title alert bossbar list_broadcast jma cenc].each { |key| check(config, true, 'Action', key) }
  %w[Tsunami SpecialEarthquake].each do |source|
    %w[broadcast title alert].each { |key| check(config, true, 'Action', source, key) }
    %w[broadcast title subtitle].each { |key| check(config, /\S/, 'Message', source, key) }
    check(config, /\S/, 'Sound', source, 'type')
    %w[volume pitch].each { |key| check(config, Numeric, 'Sound', source, key) }
  end
else
  if platform == 'velocity'
    reject_keys(config, %w[platform-config-version time-format jma-alert jma-forecast cenc-eew jma-eqlist cenc-eqlist])
  else
    reject_keys(config, %w[alert sound bossbar])
  end
  check(config, true, 'global', 'enabled')
  check(config, 'yyyy-MM-dd HH:mm:ss', 'notifications', 'time_format')
  channels = platform == 'velocity' ? %w[broadcast title alert bossbar] : %w[broadcast title]
  channels.each { |key| check(config, true, 'notifications', 'defaults', key) }
  profiles = config.fetch('notifications').fetch('sources')
  %w[jma_alert jma_forecast sichuan fujian cwa cenc_eew chongqing].each { |key| check(profiles, Hash, key) }
  %w[jma_eqlist cenc_eqlist].each { |key| check(profiles, true, key, 'broadcast') }
  %w[jma_tsunami jma_special_eq].each do |source|
    %w[message title subtitle].each { |key| check(profiles, /\S/, source, key) }
    overrides = profiles.fetch(source).fetch('channels', {})
    channels.each { |key| check(profiles, true, source, 'channels', key) if overrides.key?(key) }
    if platform == 'velocity'
      check(profiles, /\S/, source, 'sound', 'key')
      %w[volume pitch].each { |key| check(profiles, Numeric, source, 'sound', key) }
    end
  end
end

unless platform == 'bungeecord'
  path = bukkit ? %w[BossBar] : %w[notifications bossbar]
  check(config, 30, *path, 'duration_seconds')
  check(config, 3, *path, 'max_per_player')
end

tested_config = File.binread("mceew-#{platform}/target/classes/config.yml")
abort "#{jar} config.yml differs from the Maven-tested resource" unless config_text.b == tested_config
puts "#{jar}: #{descriptor}, config schema #{schema} verified"
