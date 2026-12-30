// Hold-out sample: pulls in much of the static C/C++ runtime (streams, locale, regex, files, threads, math, printf).
#include <iostream>
#include <fstream>
#include <sstream>
#include <regex>
#include <map>
#include <filesystem>
#include <thread>
#include <mutex>
#include <future>
#include <iomanip>
#include <cmath>
#include <ctime>
#include <cstdlib>
#include <cwchar>
#include <clocale>
#include <conio.h>
#include <io.h>
#include <direct.h>
#include <mbstring.h>
int wmain(int argc, wchar_t** argv) {
	std::map<std::string, double> m; std::ifstream in("x.txt"); std::string w; double d;
	while (in >> w >> d) m[w] += std::sin(d) + std::pow(d, 1.5) + std::fmod(d, 3) + std::log(d);
	std::regex re("([a-z]+)-(\\d+)"); std::smatch sm;
	for (auto& p : m) if (std::regex_search(p.first, sm, re)) std::cout << std::setw(8) << sm[1] << p.second << std::hex << 5 << "\n";
	std::wcout << std::filesystem::current_path().wstring() << L"\n";
	auto f = std::async(std::launch::async, [] { return std::rand(); }); std::mutex mu; std::thread t([&] { std::lock_guard<std::mutex> g(mu); }); t.join();
	time_t now = time(nullptr); char b[99]; wchar_t wb[99]; struct tm tmv; localtime_s(&tmv, &now); gmtime_s(&tmv, &now); strftime(b, 99, "%c %Z", &tmv); wcsftime(wb, 99, L"%c", &tmv);
	setlocale(LC_ALL, ""); _wsetlocale(LC_ALL, L"C"); printf("%s %g %lld %ls", b, d, (long long)now, wb); wprintf(L"%s %e", wb, d); sscanf_s(b, "%d %lf", &argc, &d); swscanf_s(wb, L"%d", &argc);
	_itoa_s(argc, b, 10); _ultoa_s(argc, b, 99, 16); _i64tow_s(argc, wb, 99, 10); _ui64toa_s(argc, b, 99, 10); _wtof(wb); strtoul(b, 0, 0); wcstoll(wb, 0, 0); _wtoi64(wb); strtod(b, 0); wcstof(wb, 0);
	FILE* o; fopen_s(&o, "y", "wb"); if (o) { fwrite(b, 1, 9, o); fputws(wb, o); fputs(b, o); fgets(b, 9, o); fgetws(wb, 9, o); fseek(o, 0, 0); _fseeki64(o, 1, 0); ftell(o); ungetc(1, o); fclose(o); } _wfopen_s(&o, L"z", L"r");
	_mkdir("q"); _wmkdir(L"q"); _chdir("q"); _getcwd(b, 99); _wgetcwd(wb, 99); _putch(_getch()); _cputs(b); _putenv(b); _wputenv(wb); getenv_s(nullptr, b, "PATH"); _access(b, 0); _waccess(wb, 0); remove(b); _wremove(wb); rename(b, "p"); tmpfile_s(&o);
	_mbsicmp((unsigned char*)b, (unsigned char*)b); _stricmp(b, "a"); _wcsicmp(wb, L"a"); _strnicmp(b, "a", 1); _wcsnicmp(wb, L"a", 1); _strlwr_s(b); _wcsupr_s(wb); strtok_s(b, " ", (char**)&argv); wcstombs_s(nullptr, b, wb, 9); mbstowcs_s(nullptr, wb, b, 9);
	std::stringstream ss; ss << std::put_time(&tmv, "%F") << std::fixed << d; std::wstringstream ws; ws << d << now; std::cout << ss.str() << f.get(); std::cout.imbue(std::locale(""));
	try { throw std::runtime_error(b); } catch (std::exception& e) { std::cerr << e.what(); } qsort(b, 9, 1, [](const void*, const void*) { return 0; }); atexit([] {}); return system("dir") + _wsystem(L"dir");
}
